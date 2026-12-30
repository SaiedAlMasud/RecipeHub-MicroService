"""Compare resolved Maven and npm inputs with Trivy --list-all-pkgs output."""


def maven(tree, bom):
    def coordinates(node):
        for child in node.get("children", []):
            yield (child["groupId"] + ":" + child["artifactId"], child["version"])
            yield from coordinates(child)

    expected = set(coordinates(tree))
    components = {(c["group"] + ":" + c["name"], c["version"]) for c in bom["components"]}
    if not expected or components != expected:
        raise ValueError("CycloneDX inventory differs from Maven dependency tree")
    return expected


def npm(lock):
    return {(entry.get("name", path.split("node_modules/")[-1]), entry["version"])
            for path, entry in lock["packages"].items() if path}


def verify(expected, report):
    scanned = {(pkg["Name"], pkg["Version"])
               for result in report["Results"] for pkg in result.get("Packages", [])}
    if not expected or expected - scanned:
        raise ValueError(f"Missing {len(expected - scanned)} resolved packages in Trivy inventory")
    return len(expected)
