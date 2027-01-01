#!/usr/bin/env python3
"""Create a bootable Spring Boot jar with one Playwright driver platform."""

from __future__ import annotations

import argparse
import io
import os
import sys
import zipfile
from pathlib import Path


PLATFORMS = {
    ("mac", "x64"): "mac",
    ("mac", "arm64"): "mac-arm64",
    ("linux", "x64"): "linux",
    ("linux", "arm64"): "linux-arm64",
    ("win", "x64"): "win32_x64",
}


def make_platform_driver_bundle(data: bytes, platform_dir: str) -> bytes:
    source = io.BytesIO(data)
    output = io.BytesIO()
    node_name = "node.exe" if platform_dir == "win32_x64" else "node"
    required = {
        f"driver/{platform_dir}/package/cli.js",
        f"driver/{platform_dir}/{node_name}",
        f"driver/{platform_dir}/playwright.sh" if not platform_dir.startswith("win") else f"driver/{platform_dir}/playwright.cmd",
    }
    found: set[str] = set()

    with zipfile.ZipFile(source) as bundle, zipfile.ZipFile(
        output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9
    ) as trimmed:
        for info in bundle.infolist():
            name = info.filename
            if name.startswith("driver/") and not name.startswith(f"driver/{platform_dir}/"):
                continue

            content = bundle.read(name)
            if name in required:
                found.add(name)

            new_info = zipfile.ZipInfo(name, date_time=info.date_time)
            new_info.external_attr = info.external_attr
            new_info.internal_attr = info.internal_attr
            new_info.comment = info.comment
            new_info.extra = info.extra
            trimmed.writestr(new_info, content, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)

    missing = required - found
    if missing:
        raise ValueError(f"Playwright bundle is missing required platform files: {', '.join(sorted(missing))}")
    return output.getvalue()


def trim_boot_jar(source_path: Path, target_path: Path, platform_dir: str) -> tuple[int, int]:
    target_path.parent.mkdir(parents=True, exist_ok=True)
    temp_path = target_path.with_name(f".{target_path.name}.tmp")
    source_size = source_path.stat().st_size

    try:
        with zipfile.ZipFile(source_path) as source, zipfile.ZipFile(temp_path, "w") as target:
            driver_entries = [
                info for info in source.infolist()
                if info.filename.startswith("BOOT-INF/lib/driver-bundle-") and info.filename.endswith(".jar")
            ]
            if len(driver_entries) != 1:
                raise ValueError(f"Expected one Playwright driver-bundle jar, found {len(driver_entries)}")

            driver_entry = driver_entries[0]
            trimmed_driver = make_platform_driver_bundle(source.read(driver_entry.filename), platform_dir)

            for info in source.infolist():
                data = trimmed_driver if info.filename == driver_entry.filename else source.read(info.filename)
                target.writestr(info, data)

        os.replace(temp_path, target_path)
    finally:
        if temp_path.exists():
            temp_path.unlink()

    return source_size, target_path.stat().st_size


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--os", required=True, choices=sorted({key[0] for key in PLATFORMS}))
    parser.add_argument("--arch", required=True, choices=sorted({key[1] for key in PLATFORMS}))
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()

    platform_dir = PLATFORMS.get((args.os, args.arch))
    if platform_dir is None:
        parser.error(f"unsupported target {args.os}/{args.arch}")

    try:
        before, after = trim_boot_jar(args.input, args.output, platform_dir)
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        print(f"Could not trim Playwright driver bundle: {error}", file=sys.stderr)
        return 1

    print(
        f"boot.jar for {args.os}/{args.arch}: "
        f"{before / 1024 / 1024:.1f} MiB -> {after / 1024 / 1024:.1f} MiB "
        f"({(before - after) / 1024 / 1024:.1f} MiB saved)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
