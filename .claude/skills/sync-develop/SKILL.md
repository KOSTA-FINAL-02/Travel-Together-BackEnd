---
name: sync-develop
description: PR이 머지된 뒤 로컬 develop만 원격과 같게 맞추고, 머지된 로컬 브랜치를 정리할지 묻는다. "PR 머지됐어", "develop 동기화해 줘", "새 작업 시작 전에 develop 받아 줘"처럼 develop만 최신으로 맞출 때 쓴다. 지금 작업 중인 브랜치에 develop까지 merge하려면 sync-branch를 쓴다.
allowed-tools: Bash(bash .claude/skills/sync-develop/sync.sh), Bash(git branch -d *)
---

# develop 동기화

지금 있는 브랜치는 옮기지 않고, 로컬 `develop`만 `origin/develop`과 같게 맞춘다.

## 지키는 것

- 이 스킬을 부른 것이 실행 허락이다. 계획 모드에 들어가거나 따로 허락을 받지 않고 바로 실행한다. 브랜치 삭제만 따로 묻는다.
- 브랜치를 옮기지 않는다. 커밋하지 않은 변경도 건드리지 않는다.
- 푸시, 강제 푸시, `git branch -D`, 원격 브랜치 삭제는 하지 않는다.
- 어느 단계든 실패하면 그 자리에서 멈추고, 에러 메시지와 함께 알린다. 스스로 고치지 않는다.

## 순서

1. 레포 최상위(`backend/`)에서 스크립트를 한 번 실행한다: `bash .claude/skills/sync-develop/sync.sh`
   - 스크립트가 fetch, `develop` fast-forward, 지워도 되는 브랜치 찾기까지 한다.
   - 지워도 되는 브랜치는 `develop`에 merge됐고 원격이 `gone`인 브랜치다. `main`, `develop`, `docs/guide`, `chore/skill`, 지금 브랜치는 뺀다.
   - `[멈춤]`으로 끝나면(0이 아닌 종료 코드) 출력을 그대로 보여 주고 멈춘다. fast-forward 실패면 출력에 로컬 `develop`에만 있는 커밋이 나온다.
2. 지워도 되는 브랜치가 있으면 지울지 묻는다. 사용자가 지우라고 한 브랜치만 `git branch -d 브랜치명`으로 지운다. 답이 없거나 애매하면 지우지 않는다.
3. 결과를 짧게 알린다: `develop`이 어느 커밋에서 어느 커밋으로 바뀌었는지, 지운 브랜치.
