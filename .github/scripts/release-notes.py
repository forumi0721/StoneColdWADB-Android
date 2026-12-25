#!/usr/bin/env python3
"""Generate release notes from this repository's commits since its prior release."""
import os
import re
import subprocess
from pathlib import Path


def git(*args):
    return subprocess.check_output(['git', *args], text=True).strip()


def version(tag):
    match = re.fullmatch(r'v(\d+)\.(\d+)\.(\d+)', tag)
    return tuple(map(int, match.groups())) if match else None


def main():
    tag = os.environ['RELEASE_TAG']
    current = version(tag)
    if current is None:
        raise ValueError(f'Invalid release tag: {tag}')
    git('rev-parse', '--verify', f'refs/tags/{tag}^{{commit}}')
    tags = git('tag', '--merged', tag).splitlines()
    prior = [t for t in tags if version(t) is not None and version(t) < current]
    previous = max(prior, key=version, default=None)
    revision_range = f'{previous}..{tag}' if previous else tag
    output = git('log', '--no-merges', '--format=%H%x09%s', revision_range)
    repository = os.environ['GITHUB_REPOSITORY']
    server = os.environ.get('GITHUB_SERVER_URL', 'https://github.com').rstrip('/')
    lines = ['## 변경 사항', '']
    for line in output.splitlines():
        commit, subject = line.split('\t', 1)
        lines.append(f'- {subject} ([{commit[:7]}]({server}/{repository}/commit/{commit}))')
    if not output:
        lines.append('- 이전 릴리즈 이후 새로운 커밋이 없습니다.')
    if previous:
        lines.extend(['', f'전체 변경 이력: {server}/{repository}/compare/{previous}...{tag}'])
    notes = '\n'.join(lines) + '\n'
    destination = Path('dist')
    destination.mkdir(exist_ok=True)
    (destination / 'release-notes.md').write_text(notes, encoding='utf-8')
    (destination / 'public-release-notes.md').write_text(
        '공개 APK에는 자동 업데이트 기능이 없습니다.\n\n' + notes, encoding='utf-8'
    )
    print(f'Release notes generated: {previous or "initial history"} -> {tag}')


if __name__ == '__main__':
    main()
