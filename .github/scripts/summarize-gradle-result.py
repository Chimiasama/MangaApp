#!/usr/bin/env python3

import argparse
from pathlib import Path
from xml.etree import ElementTree


def summarize_tests() -> list[str]:
    reports = sorted(Path("app/build/test-results/testDebugUnitTest").glob("**/*.xml"))
    failures = []
    for report in reports:
        try:
            root = ElementTree.parse(report).getroot()
        except ElementTree.ParseError:
            continue
        for case in root.iter("testcase"):
            for failure in case:
                if failure.tag not in {"failure", "error"}:
                    continue
                detail = failure.get("message")
                if not detail:
                    lines = (failure.text or "").strip().splitlines()
                    detail = lines[0] if lines else "Sem mensagem de erro no relatório."
                detail = " ".join(detail.split())[:1200]
                name = f"{case.get('classname', 'teste desconhecido')}.{case.get('name', 'caso desconhecido')}"
                failures.append(f"- `{name}`: {detail}")
    return failures


def summarize_lint() -> list[str]:
    report = Path("app/build/reports/lint-results-debug.xml")
    if not report.is_file():
        return []
    try:
        root = ElementTree.parse(report).getroot()
    except ElementTree.ParseError:
        return []
    issues = []
    for issue in root.iter("issue"):
        location = issue.find("location")
        where = ""
        if location is not None:
            where = location.get("file", "")
            if location.get("line"):
                where += f":{location.get('line')}"
        severity = issue.get("severity", "issue")
        label = f"{severity} {issue.get('id', '')}".strip()
        message = " ".join(issue.get("message", "Sem descrição.").split())[:1200]
        priority = 0 if severity.lower() in {"error", "fatal"} else 1
        issues.append((priority, f"- `{where}` ({label}): {message}" if where else f"- ({label}): {message}"))
    return [issue for _, issue in sorted(issues)]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("kind", choices=("build", "tests", "lint"))
    parser.add_argument("label")
    parser.add_argument("status")
    parser.add_argument("log", type=Path)
    args = parser.parse_args()

    if args.status == "success":
        print(f"## {args.label}: aprovado\n\nA verificação terminou sem erros.")
        return

    print(f"## {args.label}: falhou\n")
    if args.kind == "tests":
        details = summarize_tests()
    elif args.kind == "lint":
        details = summarize_lint()
    else:
        details = []

    if details:
        print("Falhas encontradas:\n")
        print("\n".join(details[:30]))
        if len(details) > 30:
            print(f"\nMais {len(details) - 30} falha(s) não exibida(s); consulte o artefato de relatórios.")
    elif args.log.is_file():
        print("Detalhes recentes do Gradle (logs completos na aba **Logs**):\n")
        print("```text")
        print("\n".join(args.log.read_text(errors="replace").splitlines()[-80:]))
        print("```")
    else:
        print("O Gradle falhou antes de gerar relatórios ou logs consultáveis.")


if __name__ == "__main__":
    main()
