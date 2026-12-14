import contextlib
import io
from pathlib import Path
import runpy
import tempfile
import unittest


scanner = runpy.run_path(str(Path(__file__).resolve().parents[1] / "check-hardcoded-text.py"))


class HardcodedTextTest(unittest.TestCase):
    def test_ui_arguments_and_semantics(self):
        source = '''
// Text("Comment")
val url = "https://example.org"
Text(
    text = if (online) "Play" else """Нет сети""",
    modifier = Modifier.testTag("play_button"),
)
Icon(painterResource(R.drawable.ic_back), contentDescription = "Go back")
Toast.makeText(context, "Done", Toast.LENGTH_SHORT)
Text(stringResource(R.string.retry))
Text("${channel.name}")
Modifier.semantics { stateDescription = "Playing" }
'''
        self.assertEqual(list(scanner["code_findings"](source)), [
            (5, "Text.text", '"Play"'),
            (5, "Text.text", '"""Нет сети"""'),
            (8, "Icon.contentDescription", '"Go back"'),
            (9, "makeText.text", '"Done"'),
            (12, "stateDescription", '"Playing"'),
        ])

    def test_android_xml(self):
        source = '''<root xmlns:a="http://schemas.android.com/apk/res/android"
            xmlns:tools="http://schemas.android.com/tools">
            <TextView a:text="Привет" a:hint="@string/example" tools:text="Preview"/>
            <application a:label="${appLabel}"/>
        </root>'''
        self.assertEqual(scanner["xml_findings"](source), [(3, "android:text", "Привет")])

    def test_source_scope_and_status(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for name, content in {
                "platforms/android/src/main/java/Screen.kt": 'Text(stringResource(R.string.play))',
                "platforms/android/src/testDebug/java/ScreenTest.kt": 'Text("Fixture")',
                "platforms/android/build/generated/java/Generated.kt": 'Text("Generated")',
                "platforms/android/src/main/res/values-ru/strings.xml": '<resources/>',
                "platforms/android/src/debug/res/layout/screen.xml": '<View/>',
            }.items():
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content, encoding="utf-8")

            output = io.StringIO()
            errors = io.StringIO()
            with contextlib.redirect_stdout(output), contextlib.redirect_stderr(errors):
                self.assertEqual(scanner["main"](root), 0)
                (root / "platforms/android/src/main/java/Screen.kt").write_text('Text("Play")', encoding="utf-8")
                self.assertEqual(scanner["main"](root), 1)
                (root / "platforms/android/src/debug/res/layout/screen.xml").write_text("<View", encoding="utf-8")
                self.assertEqual(scanner["main"](root), 2)

            self.assertIn("platforms/android/src/main/java/Screen.kt:1: Text.text:", output.getvalue())
            self.assertIn("platforms/android/src/debug/res/layout/screen.xml:", errors.getvalue())


if __name__ == "__main__":
    unittest.main()
