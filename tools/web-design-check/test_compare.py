import contextlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest


spec = importlib.util.spec_from_file_location("compare", Path(__file__).with_name("compare.py"))
compare = importlib.util.module_from_spec(spec)
spec.loader.exec_module(compare)


class CompareTest(unittest.TestCase):
    def test_matching_and_missing_resource(self):
        with tempfile.TemporaryDirectory() as directory:
            original, packaged = [Path(directory) / name for name in ("original", "packaged")]
            for root in (original, packaged):
                (root / "assets").mkdir(parents=True)
                for name in compare.ENTRYPOINTS + ("assets/font.woff", "assets/poster.jpg"):
                    (root / name).write_bytes(name.encode())

            def run(expected_code):
                output = io.StringIO()
                with contextlib.redirect_stdout(output):
                    self.assertEqual(compare.main([str(original), str(packaged)]), expected_code)
                return json.loads(output.getvalue())

            self.assertEqual(run(0)["status"], "equal")
            (packaged / "assets/font.woff").unlink()
            result = run(1)
            self.assertEqual(result["missing"], ["assets/font.woff"])
            self.assertEqual(result["changed"], [])
            (packaged / "app.js").write_text("changed", encoding="utf-8")
            self.assertEqual(run(1)["changed"], ["app.js"])
            (original / "index.html").unlink()
            self.assertEqual(run(2)["status"], "not_checked")


if __name__ == "__main__":
    unittest.main()
