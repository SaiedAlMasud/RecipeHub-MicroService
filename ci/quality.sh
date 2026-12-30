#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "${BASH_SOURCE[0]}")/.."
out="${1:-backend/target/ci-quality/spotbugs.json}"
mkdir -p "$(dirname "$out")"
rm -f -- "$out" backend/*/target/spotbugsXml.xml
./backend/mvnw -B -f backend/pom.xml -Pci-quality compile spotbugs:spotbugs
python3 -B - "$out" <<'PY'
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
sys.path.insert(0, 'ci/security')
from policy import blocks, exceptions
allowed = exceptions(json.loads(Path('ci/security/exceptions.json').read_text()))
findings = []
for module in ('auth-service', 'recipe-service', 'interaction-service'):
    root = ET.parse(Path('backend', module, 'target/spotbugsXml.xml')).getroot()
    if root.tag != 'BugCollection' or root.find('Errors').get('errors') != '0':
        raise SystemExit('SpotBugs analysis failed')
    for bug in root.findall('BugInstance'):
        priority = int(bug.attrib['priority'])
        cls = bug.find('Class').attrib['classname']
        kind = bug.attrib['type']
        if not re.fullmatch(r'[\w.$]+', cls) or not re.fullmatch(r'\w+', kind):
            raise SystemExit('Invalid SpotBugs finding')
        finding = dict(scanner='spotbugs', finding=kind, target=module,
                       component=cls, version='4.9.8.0',
                       severity={1:'HIGH', 2:'MEDIUM', 3:'LOW'}[priority])
        finding['blocking'] = blocks(finding, allowed)
        findings.append(finding)
Path(sys.argv[1]).write_text(json.dumps(findings, indent=2) + '\n')
sys.exit(any(f['blocking'] for f in findings))
PY
