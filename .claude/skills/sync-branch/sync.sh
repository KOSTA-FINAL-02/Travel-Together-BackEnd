#!/usr/bin/env bash
# 로컬 develop을 최신으로 맞춘 뒤(sync-develop/sync.sh), 지금 작업 브랜치에 develop을 merge한다.
# 푸시는 하지 않는다. 충돌은 풀지 않고, merge --abort도 하지 않는다.
# 실패하면 이유를 출력하고 1로 끝낸다.
set -u

script_dir=$(cd "$(dirname "$0")" && pwd)
bash "$script_dir/../sync-develop/sync.sh" || exit 1

echo
current=$(git branch --show-current)
case "$current" in
	develop | main)
		echo "지금 브랜치가 $current라서 merge하지 않는다"
		exit 0
		;;
	"")
		echo "[멈춤] 브랜치에 있지 않다 (detached HEAD)" >&2
		exit 1
		;;
esac

before=$(git rev-parse HEAD)
if ! out=$(git merge develop -m "🔀 merge: develop 브랜치 병합" 2>&1); then
	echo "$out" >&2
	conflicts=$(git diff --name-only --diff-filter=U)
	if [ -n "$conflicts" ]; then
		echo "충돌 파일:" >&2
		echo "$conflicts" | sed 's/^/  /' >&2
		echo "[멈춤] merge 충돌. 팀 규칙대로 이 작업 브랜치($current)에서 푼다" >&2
	else
		echo "[멈춤] merge 실패" >&2
	fi
	exit 1
fi

if [ "$(git rev-parse HEAD)" = "$before" ]; then
	echo "$current: 이미 develop이 반영돼 있다"
else
	count=$(git rev-list --count "$before..HEAD")
	echo "$current ← develop merge 완료 (새로 들어온 커밋 ${count}개)"
	git log --oneline "$before..HEAD" | sed 's/^/  /'
fi
echo "푸시는 하지 않았다"
