"""Read the same source-scoped impact tags consumed by ArenaObjects on accepted damage."""
import math
import re
from pathlib import Path

PREFIX = "mobarena.status/"
SCOPES = {"hit", "direct", "bank", "fooled", "return"}


def impact_rules(root: Path, buffs=None):
    result = {}
    for path in sorted((root / "datapack/data").glob("*/function/**/*.mcfunction")):
        parts = path.relative_to(root / "datapack/data").parts
        namespace = parts[0]
        function = namespace + ":" + "/".join(parts[2:])[:-len(".mcfunction")]
        rows = []
        for tag in sorted(set(re.findall(r'"(mobarena\.status/[^"\s]+)"', path.read_text(encoding="utf-8")))):
            fields = tag[len(PREFIX):].split("/")
            if len(fields) != 7 or fields[0] not in SCOPES or not re.fullmatch(r"[a-z0-9][a-z0-9_-]{0,47}", fields[1]):
                raise ValueError(f"Invalid impact status in {function}: {tag}")
            scope, key = fields[:2]
            duration, stacks = int(fields[2]), int(fields[6])
            base, ap, ad = map(float, fields[3:6])
            if (not 1 <= duration <= 1200 or not 1 <= stacks <= 100
                    or not all(math.isfinite(value) for value in (base, ap, ad))
                    or not 0 <= base <= 1_000_000 or not 0 <= ap <= 10 or not 0 <= ad <= 10
                    or buffs is not None and key not in buffs):
                raise ValueError(f"Invalid impact status magnitude in {function}: {tag}")
            rows.append({"scope": scope, "key": key, "duration": duration, "strength": base,
                         "apRatio": ap, "adRatio": ad, "stacks": stacks})
        if len(rows) > 8:
            raise ValueError(f"Too many impact status rules in {function}")
        if rows:
            result[function] = rows
    return result
