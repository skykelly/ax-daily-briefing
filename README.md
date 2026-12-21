# AX 브리핑 음성 발행

본인 전용 비공개 저장소의 main 브랜치에서 사용합니다. 원고는 Git 기록에, MP3는 Releases에 남습니다. 협업자 접근 권한을 확인하고 Google Gemini에 전송 가능한 원고만 사용하세요.

1. Settings → Secrets and variables → Actions → New repository secret에서 GEMINI_API_KEY를 등록합니다. 모델 변경은 같은 메뉴의 Variables에서 GEMINI_TTS_MODEL로 지정합니다.
2. Actions → AX audio → Run workflow에서 sample로 시험합니다. 실제 API 사용료가 발생할 수 있습니다.
3. 매일 기존 브리핑 작업에서 확정된 원고 한 파일만 inbox/YYYY-MM-DD.txt로 main에 커밋합니다. 날짜는 한국 발행일입니다. GitHub Actions의 GITHUB_TOKEN으로 푸시하면 후속 실행이 생기지 않으므로 외부 GitHub 연결을 사용합니다.
4. Releases에서 MP3를 엽니다. 재실행 시 Run workflow에서 날짜를 지정합니다. 같은 날짜 파일은 교체됩니다. 자동 다운로드는 포함하지 않습니다.

기사 사이에 빈 줄을 두고 기사마다 sample.txt처럼 [M]과 [F] 모두 포함합니다. 출처 URL과 내부 자료는 제외합니다. 원고 1건당 API 1회가 기본이며 일시 오류는 최대 2회 추가 시도합니다.

