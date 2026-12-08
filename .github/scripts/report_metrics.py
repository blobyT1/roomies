import os
from pathlib import Path
from xml.etree import ElementTree


def coverage(report, counter_type):
    counter = report.find(f"counter[@type='{counter_type}']")
    if counter is None:
        return "n/a"
    covered = int(counter.attrib["covered"])
    total = covered + int(counter.attrib["missed"])
    return f"{covered / total:.2%}" if total else "n/a"


def main():
    suites = [
        ElementTree.parse(path).getroot()
        for path in Path("target/surefire-reports").glob("TEST-*.xml")
    ]
    counts = {
        name: sum(int(suite.attrib[name]) for suite in suites)
        for name in ("tests", "failures", "errors", "skipped")
    }
    passed = counts["tests"] - counts["failures"] - counts["errors"] - counts["skipped"]
    if passed <= 0 or counts["failures"] or counts["errors"]:
        raise SystemExit("Badge generation requires successful Surefire test results.")

    report = ElementTree.parse("target/site/jacoco/jacoco.xml").getroot()
    line_coverage = coverage(report, "LINE")
    branch_coverage = coverage(report, "BRANCH")
    with Path(os.environ["GITHUB_OUTPUT"]).open("a", encoding="utf-8") as output:
        print(f"tests={passed} passed", f"coverage={line_coverage}", f"branches={branch_coverage}",
              sep="\n", file=output)

    with Path(os.environ["GITHUB_STEP_SUMMARY"]).open("a", encoding="utf-8") as summary:
        print("### Backend test reports\n", file=summary)
        print(f"- Tests: {passed} passed, {counts['skipped']} skipped", file=summary)
        print(f"- Line coverage: {line_coverage}", file=summary)
        print(f"- Branch coverage: {branch_coverage}", file=summary)


if __name__ == "__main__":
    main()
