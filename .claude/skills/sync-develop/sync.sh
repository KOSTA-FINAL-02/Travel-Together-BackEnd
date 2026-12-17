#!/usr/bin/env bash
# 로컬 develop을 origin/develop과 같게 맞추고, 지워도 되는 로컬 브랜치를 보여 준다.
# 지금 브랜치는 옮기지 않는다. 푸시·브랜치 삭제는 하지 않는다.
# 실패하면 이유를 출력하고 1로 끝낸다.
set -u

fail() {
	echo "[멈춤] $1" >&2
	exit 1
}

# 1. 원격 정보 받기
git fetch --prune origin || fail "git fetch --prune origin 실패"

# 2. 로컬 develop을 최신으로 맞추기
current=$(git branch --show-current)
before=$(git rev-parse --short develop 2>/dev/null) || fail "로컬 develop 브랜치가 없다"

if [ "$current" = "develop" ]; then
	update_cmd=(git pull --ff-only)
else
	update_cmd=(git fetch origin develop:develop)
fi

if ! out=$("${update_cmd[@]}" 2>&1); then
	echo "$out" >&2
	local_only=$(git log --oneline origin/develop..develop)
	if [ -n "$local_only" ]; then
		echo "로컬 develop에만 있는 커밋:" >&2
		echo "$local_only" | sed 's/^/  /' >&2
		fail "fast-forward가 안 된다. 로컬 develop에 따로 커밋이 있다"
	fi
	fail "develop 갱신 실패: ${update_cmd[*]}"
fi

after=$(git rev-parse --short develop)
if [ "$before" = "$after" ]; then
	echo "develop: 이미 최신 ($after)"
else
	count=$(git rev-list --count "$before..$after")
	echo "develop: $before → $after (새 커밋 ${count}개)"
fi

# 3. 지워도 되는 로컬 브랜치: develop에 merge됐고 원격이 gone인 브랜치
gone=$(git for-each-ref --format='%(refname:short) %(upstream:track)' refs/heads | awk '$2 == "[gone]" { print $1 }')
merged=$(git branch --merged develop --format='%(refname:short)')
candidates=$(comm -12 <(echo "$gone" | sort) <(echo "$merged" | sort) |
	grep -vxF -e main -e develop -e docs/guide -e chore/skill -e "$current" || true)

echo "지워도 되는 로컬 브랜치:"
if [ -n "$candidates" ]; then
	echo "$candidates" | sed 's/^/  /'
else
	echo "  없음"
fi
