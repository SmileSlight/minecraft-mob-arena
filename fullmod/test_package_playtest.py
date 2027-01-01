"""Run with python -m unittest test_package_playtest from fullmod."""
import hashlib
import io
import json
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest.mock import patch
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

import package_playtest


class PackagePlaytestTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.dest = self.root / "dist"
        self.dest.mkdir()
        self.pack = self.dest / "MobArena-Fabric-1.0.mrpack"
        self.sums = self.dest / "SHA256SUMS"

    def make_jar(self, prefix="mobarena", mod_id="mobarena"):
        jar = self.root / f"{prefix}-1.0.jar"
        metadata = {"id": mod_id, "version": "1.0", "name": "Test · 示例",
                    "depends": {"minecraft": "1.21.11", "fabricloader": ">=0.18.4"}}
        with ZipFile(jar, "w") as archive:
            archive.writestr("fabric.mod.json", json.dumps(metadata))
            archive.writestr("fixture", b"x" * (1024 * 1024 + 1))
        return jar

    def test_streamed_pack_and_checksums(self):
        jar = self.make_jar()
        old = self.dest / "previous.mrpack"
        old.write_bytes(b"previous")
        release = self.dest / jar.name
        release.write_bytes(b"stale")
        # Reading either complete artifact into memory defeats streaming.
        with patch.object(Path, "read_bytes", side_effect=AssertionError("whole-file read")), \
                redirect_stdout(io.StringIO()):
            package_playtest.package(jar, self.dest)
        self.assertEqual(release.read_bytes(), jar.read_bytes())
        with ZipFile(self.pack) as archive:
            index, embedded = archive.infolist()
            self.assertEqual(index.filename, "modrinth.index.json")
            self.assertEqual(index.compress_type, ZIP_DEFLATED)
            self.assertEqual(json.loads(archive.read(index))["name"], "Test · 示例")
            self.assertEqual(embedded.filename, "overrides/mods/" + jar.name)
            self.assertEqual(embedded.compress_type, ZIP_STORED)
            self.assertEqual(archive.read(embedded), jar.read_bytes())
            for item in (index, embedded):
                self.assertEqual(item.date_time, (1980, 1, 1, 0, 0, 0))
        expected = "".join(f"{hashlib.sha256(f.read_bytes()).hexdigest()}  {f.name}\n"
                           for f in sorted((old, release, self.pack), key=lambda p: p.name))
        self.assertEqual(self.sums.read_bytes(), expected.encode("ascii"))

    def test_in_place_legacy_jar_and_no_checksums(self):
        jar = self.make_jar("mobarena-skeleton")
        release = jar.rename(self.dest / jar.name)
        original = release.read_bytes()
        self.sums.write_bytes(b"untouched")
        with patch.object(package_playtest.hashlib, "sha256", side_effect=AssertionError("digest")), \
                redirect_stdout(io.StringIO()):
            package_playtest.package(release, self.dest, checksums=False)
            first = self.pack.read_bytes()
            package_playtest.package(release, self.dest, checksums=False)
        self.assertEqual(first, self.pack.read_bytes())
        self.assertEqual(release.read_bytes(), original)
        self.assertEqual(self.sums.read_bytes(), b"untouched")
        with ZipFile(self.pack) as archive:
            self.assertEqual(archive.read("overrides/mods/" + jar.name), original)

    def test_invalid_input_leaves_destination_empty(self):
        for jar in (self.make_jar("wrong-name"), self.make_jar(mod_id="other")):
            with self.subTest(jar=jar.name), self.assertRaises(ValueError):
                package_playtest.package(jar, self.dest)
            self.assertEqual(list(self.dest.iterdir()), [])
