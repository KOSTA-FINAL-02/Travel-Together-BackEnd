---
name: sync-develop
description: PR이 머지된 뒤 로컬 develop만 원격과 같게 맞추고, 머지된 로컬 브랜치를 정리할지 묻는다. "PR 머지됐어", "develop 동기화해 줘", "새 작업 시작 전에 develop 받아 줘"처럼 develop만 최신으로 맞출 때 쓴다. 지금 작업 중인 브랜치에 develop까지 merge하려면 sync-branch를 쓴다.
---

# develop 동기화

지금 있는 브랜치는 옮기지 않고, 로컬 `develop`만 `origin/develop`과 같게 맞춘다.

## 지키는 것

- 브랜치를 옮기지 않는다. 커밋하지 않은 변경도 건드리지 않는다.
- 푸시, 강제 푸시, `git branch -D`, 원격 브랜치 삭제는 하지 않는다.
- 어느 단계든 실패하면 그 자리에서 멈추고, 에러 메시지와 함께 알린다. 스스로 고치지 않는다.

## 순서

1. 원격 정보를 받는다: `git fetch --prune origin`
2. 로컬 `develop`을 최신으로 맞춘다. 지금 브랜치는 `git branch --show-current`로 확인한다.
   - 지금 브랜치가 `develop`이면 `git pull --ff-only`
   - 그 밖의 브랜치면 `git fetch origin develop:develop`
   - fast-forward가 안 돼서 실패하면 로컬 `develop`에 따로 커밋이 있다는 뜻이다. `git log --oneline origin/develop..develop`으로 그 커밋을 보여 주고 멈춘다.
3. 지워도 되는 로컬 브랜치를 보여 준다.
   - `git branch --merged develop`에서 `main`, `develop`, `docs/guide`, 지금 브랜치를 뺀 목록을 보여 준다.
   - 사용자가 지우라고 한 브랜치만 `git branch -d 브랜치명`으로 지운다. 답이 없거나 애매하면 지우지 않는다.
   - `git branch -vv`에서 원격이 `gone`인데 `develop`에 머지되지 않은 브랜치는 따로 알리기만 한다.
4. 원격에 남은 브랜치를 알린다.
   - `git branch -r --merged origin/develop`에서 `origin/HEAD`, `origin/main`, `origin/develop`, `origin/docs/guide`를 뺀 목록을 보여 준다.
   - 지우지 않는다. GitHub PR 화면의 「Delete branch」로 지우라고 안내한다.
5. 결과를 짧게 알린다: `develop`이 어느 커밋에서 어느 커밋으로 바뀌었는지, 지운 브랜치, 남은 브랜치.
