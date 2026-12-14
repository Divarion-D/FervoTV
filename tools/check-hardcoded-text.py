#!/usr/bin/env python3
"""Find inline UI text in Android source sets without building the app.

Exit with 0 for no findings, 1 for findings, or 2 if a file could not be scanned.
"""

import re
import sys
from pathlib import Path
from xml.parsers import expat


ROOT = Path(__file__).resolve().parents[1]
# Each tuple follows the API's positional arguments and names its text arguments.
TEXT_ARGUMENTS = {
    "Text": ("text",),
    "BasicText": ("text",),
    "AnnotatedString": ("text",),
    "Icon": (None, "contentDescription"),
    "Image": (None, "contentDescription"),
    "AsyncImage": (None, "contentDescription"),
    "makeText": (None, "text"),
    "Toast": ("text",),
    "showSnackbar": ("message", "actionLabel"),
    "NotificationChannel": (None, "name"),
    "createChooser": (None, "title"),
    "setText": ("text",),
    "setHint": ("hint",),
    "setTitle": ("title",),
    "setMessage": ("message",),
    "setContentTitle": ("title",),
    "setContentText": ("text",),
    "setContentDescription": ("contentDescription",),
    "setPositiveButton": ("text",),
    "setNegativeButton": ("text",),
    "setNeutralButton": ("text",),
    "ActionSheet": ("title",),
    "ConfirmDialog": ("title", "text", "action"),
    "DocScreen": ("title",),
    "EmptyState": (None, "title", "hint"),
    "FilterChip": ("text",),
    "IconLabel": (None, "text"),
    "PageButton": (None, "label"),
    "PageHeading": ("text",),
    "Pill": (None, "label", "key"),
    "SearchField": (None, None, "hint"),
    "SeasonTab": ("label",),
    "SectionTitle": ("text",),
    "SheetItem": (None, "label"),
    "TextDialog": ("title", None, "hint"),
    "ToolButton": (None, "description"),
    "ToolChip": (None, "text"),
}
SEMANTICS = {"contentDescription", "stateDescription", "paneTitle"}
XML_TEXT = SEMANTICS | {
    "text", "hint", "label", "title", "titleCondensed", "summary", "summaryOn",
    "summaryOff", "dialogTitle", "dialogMessage", "positiveButtonText",
    "negativeButtonText", "textOn", "textOff", "accessibilityPaneTitle",
}
ANDROID = "http://schemas.android.com/apk/res/android"
TOKEN = re.compile(
    r'(?P<comment>//[^\n]*|/\*[\s\S]*?\*/)'
    r'|(?P<string>"""[\s\S]*?"""|"(?:\\[\s\S]|\$\{[^{}]*\}|[^"\\\n])*")'
    r"|(?P<char>'(?:\\.|[^'\\\n])')"
    r'|(?:\w+|->|==|!=|\S)'
)
TEMPLATE = re.compile(r'\\.|\$\{[^{}]*\}|\$[A-Za-z_]\w*')
CLOSE = {"(": ")", "[": "]", "{": "}"}


def has_text(value):
    return any(character.isalpha() for character in value)


def code_findings(source):
    # shortcut: literals assigned elsewhere are missed, use a lint detector if data-flow checks are needed.
    tokens = [match for match in TOKEN.finditer(source) if match.lastgroup != "comment"]
    values = [token.group() for token in tokens]
    groups = {}
    stack = []
    for index, value in enumerate(values):
        if value in CLOSE:
            stack.append(index)
        elif stack and value == CLOSE[values[stack[-1]]]:
            groups[stack.pop()] = index

    findings = {}

    def report(index, context):
        token = tokens[index]
        if token.lastgroup == "string" and has_text(TEMPLATE.sub("", token.group())):
            findings.setdefault(token.start(), (context, token.group()))

    for index, value in enumerate(values):
        if value in SEMANTICS and values[index + 1:index + 2] == ["="] and index + 2 < len(tokens):
            report(index + 2, value)

        parameters = TEXT_ARGUMENTS.get(value)
        opening = index + 1
        if not parameters or values[opening:opening + 1] != ["("] or opening not in groups:
            continue
        end = groups[opening]
        cursor = opening + 1
        position = 0
        while cursor < end:
            name = parameters[position] if position < len(parameters) else None
            if values[cursor + 1:cursor + 2] == ["="]:
                name = values[cursor] if values[cursor] in parameters else None
                cursor += 2
            while cursor < end and values[cursor] != ",":
                # Nested calls are scanned independently, with their own text arguments.
                if cursor in groups:
                    cursor = groups[cursor] + 1
                else:
                    if name:
                        report(cursor, f"{value}.{name}")
                    cursor += 1
            cursor += 1
            position += 1

    for offset, (context, literal) in sorted(findings.items()):
        yield source.count("\n", 0, offset) + 1, context, literal


def xml_findings(source):
    findings = []
    parser = expat.ParserCreate(namespace_separator=" ")

    def check_element(_name, attributes):
        for key, value in attributes.items():
            namespace, _, attribute = key.rpartition(" ")
            value = value.strip()
            if namespace == ANDROID and attribute in XML_TEXT and has_text(value):
                if not value.startswith(("@", "?")) and not re.fullmatch(r'\$\{\w+\}', value):
                    findings.append((parser.CurrentLineNumber, f"android:{attribute}", value))

    parser.StartElementHandler = check_element
    parser.Parse(source, True)
    return findings


def source_files(root):
    for source_set in sorted([*root.glob("*/src/*"), *root.glob("platforms/*/src/*")]):
        if not source_set.is_dir() or source_set.name.startswith(("test", "androidTest", "testFixtures")):
            continue
        for folder in ("java", "kotlin"):
            for path in sorted((source_set / folder).rglob("*")):
                if path.is_file() and path.suffix in {".kt", ".java"}:
                    yield path, code_findings
        manifest = source_set / "AndroidManifest.xml"
        if manifest.is_file():
            yield manifest, xml_findings
        for path in sorted((source_set / "res").glob("*/*.xml")):
            if not path.parent.name.startswith(("values", "raw")):
                yield path, xml_findings


def main(root=ROOT):
    count = 0
    failed = False
    for path, scan in source_files(root):
        relative = path.relative_to(root)
        try:
            for line, context, value in scan(path.read_text(encoding="utf-8")):
                print(f"{relative}:{line}: {context}: {value!r}")
                count += 1
        except (OSError, UnicodeError, expat.ExpatError) as error:
            print(f"{relative}: {error}", file=sys.stderr)
            failed = True
    print(f"Hardcoded UI text: {count}")
    return 2 if failed else int(count > 0)


if __name__ == "__main__":
    sys.exit(main())
