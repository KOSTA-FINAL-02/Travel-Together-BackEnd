---
name: sync-branch
description: 다른 사람 PR이 머지돼서 develop을 최신으로 맞추고, 지금 작업 중인 브랜치에도 develop을 merge한다. "작업 브랜치도 develop이랑 맞춰 줘", "다른 사람 PR 머지됐어, 내 브랜치에 반영해 줘", "지침서 고치기 전에 docs/guide 최신으로 맞춰 줘"처럼 작업 브랜치까지 맞출 때 쓴다. develop만 맞추려면 sync-develop을 쓴다.
---

# develop + 작업 브랜치 동기화

로컬 `develop`을 최신으로 맞춘 뒤, 지금 있는 작업 브랜치에 `develop`을 merge한다.

## 지키는 것

- 푸시, 강제 푸시, `git branch -D`, 원격 브랜치 삭제는 하지 않는다.
- 충돌을 스스로 풀지 않는다. `git merge --abort`도 사용자가 말하기 전에는 하지 않는다.
- 어느 단계든 실패하면 그 자리에서 멈추고, 에러 메시지와 함께 알린다.

## 순서

1. `.claude/skills/sync-develop/SKILL.md`의 순서 1~4를 그대로 한다. 거기서 멈추면 여기서도 멈춘다.
2. 지금 브랜치를 `git branch --show-current`로 확인한다. `develop`이나 `main`이면 merge하지 않고 끝낸다.
3. 지금 브랜치에 `develop`을 merge한다: `git merge develop -m "🔀 merge: develop 브랜치 병합"`
   - 이미 최신이면 그렇다고 알리고 끝낸다.
   - 충돌이 나면 `git diff --name-only --diff-filter=U`로 충돌 파일 목록을 보여 주고 멈춘다. 팀 규칙대로 충돌은 이 작업 브랜치에서 푼다고 안내한다.
4. 결과를 짧게 알린다: merge한 브랜치, 새로 들어온 커밋 수(`git log --oneline ORIG_HEAD..HEAD`), 푸시는 하지 않았다는 것.
