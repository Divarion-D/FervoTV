import contextlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch


spec = importlib.util.spec_from_file_location("compare", Path(__file__).with_name("compare.py"))
compare = importlib.util.module_from_spec(spec)
spec.loader.exec_module(compare)


class CompareTest(unittest.TestCase):
    def test_matching_and_missing_resource(self):
        with tempfile.TemporaryDirectory() as directory:
            original, packaged = [Path(directory) / name for name in ("original", "packaged")]
            for root in (original, packaged):
                (root / "assets").mkdir(parents=True)
                for name in compare.ENTRYPOINTS + ("assets/font.woff", "assets/poster.jpg", "assets/demo-ru.vtt"):
                    (root / name).write_bytes(name.encode())
            manifest = Path(directory) / "resources.json"
            manifest.write_text(json.dumps({"reference": compare.inventory(original)}), encoding="utf-8")
            self.addCleanup(patch.stopall)
            patch.object(compare, "MANIFEST", manifest).start()

            def run(expected_code):
                output = io.StringIO()
                with contextlib.redirect_stdout(output):
                    self.assertEqual(compare.main([str(original), str(packaged)]), expected_code)
                return json.loads(output.getvalue())

            self.assertEqual(run(0)["status"], "equal")
            pinned = manifest.read_text(encoding="utf-8")
            for invalid in ([], None, 1, "invalid", {"reference": []}):
                manifest.write_text(json.dumps(invalid), encoding="utf-8")
                self.assertEqual(run(2)["status"], "not_checked")
            manifest.write_text(pinned, encoding="utf-8")
            (packaged / "assets/font.woff").unlink()
            result = run(1)
            self.assertEqual(result["missing"], ["assets/font.woff"])
            self.assertEqual(result["changed"], [])
            (packaged / "app.js").write_text("changed", encoding="utf-8")
            self.assertEqual(run(1)["changed"], ["app.js"])
            for root in (original, packaged):
                (root / "assets/demo-ru.vtt").unlink()
            result = run(2)
            self.assertEqual(result["original_missing"], ["assets/demo-ru.vtt"])
            (original / "assets/demo-ru.vtt").write_bytes(b"changed subtitles")
            self.assertEqual(run(2)["original_changed"], ["assets/demo-ru.vtt"])
            (original / "index.html").unlink()
            self.assertEqual(run(2)["status"], "not_checked")


if __name__ == "__main__":
    unittest.main()
