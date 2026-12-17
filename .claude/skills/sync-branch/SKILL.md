---
name: sync-branch
description: 다른 사람 PR이 머지돼서 develop을 최신으로 맞추고, 지금 작업 중인 브랜치에도 develop을 merge한다. "작업 브랜치도 develop이랑 맞춰 줘", "다른 사람 PR 머지됐어, 내 브랜치에 반영해 줘", "지침서 고치기 전에 docs/guide 최신으로 맞춰 줘"처럼 작업 브랜치까지 맞출 때 쓴다. develop만 맞추려면 sync-develop을 쓴다.
allowed-tools: Bash(bash .claude/skills/sync-branch/sync.sh), Bash(git branch -d *)
---

# develop + 작업 브랜치 동기화

로컬 `develop`을 최신으로 맞춘 뒤, 지금 있는 작업 브랜치에 `develop`을 merge한다.

## 지키는 것

- 이 스킬을 부른 것이 실행 허락이다. 계획 모드에 들어가거나 따로 허락을 받지 않고 바로 실행한다. 브랜치 삭제만 따로 묻는다.
- 푸시, 강제 푸시, `git branch -D`, 원격 브랜치 삭제는 하지 않는다.
- 충돌을 스스로 풀지 않는다. `git merge --abort`도 사용자가 말하기 전에는 하지 않는다.
- 어느 단계든 실패하면 그 자리에서 멈추고, 에러 메시지와 함께 알린다.

## 순서

1. 레포 최상위(`backend/`)에서 스크립트를 한 번 실행한다: `bash .claude/skills/sync-branch/sync.sh`
   - 스크립트가 `sync-develop/sync.sh`(fetch, `develop` fast-forward, 지워도 되는 브랜치 찾기)를 먼저 돌린 뒤, 지금 브랜치에 `git merge develop -m "🔀 merge: develop 브랜치 병합"`을 한다. 지금 브랜치가 `develop`이나 `main`이면 merge하지 않는다.
   - `[멈춤]`으로 끝나면(0이 아닌 종료 코드) 출력을 그대로 보여 주고 멈춘다. 충돌이면 출력에 충돌 파일 목록이 나온다. 팀 규칙대로 충돌은 이 작업 브랜치에서 푼다고 안내한다.
2. 지워도 되는 브랜치가 있으면 지울지 묻는다. 사용자가 지우라고 한 브랜치만 `git branch -d 브랜치명`으로 지운다. 답이 없거나 애매하면 지우지 않는다.
3. 결과를 짧게 알린다: `develop`이 어떻게 바뀌었는지, merge한 브랜치와 새로 들어온 커밋 수, 지운 브랜치, 푸시는 하지 않았다는 것.
