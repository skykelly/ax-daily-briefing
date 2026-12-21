import base64, json, os, re, subprocess, sys, tempfile, time
from pathlib import Path
from urllib import request, error

VOICES = {'M': ('Jun', 'Charon'), 'F': ('Seo', 'Laomedeia')}
STYLE = """한국어 출근길 경제 라디오. Jun은 낮고 차분하게, Seo는 밝고 명료하게.
두 사람이 서로의 말을 듣고 이어가듯 자연스러운 존댓말로 진행하세요.
숫자와 단위는 또렷하게, 문장 끝은 과장 없이 짧게 쉬세요.
아래 대사만 그대로 발화하세요. 화자명, 효과음, 추가 설명은 제외하세요.

"""

def payload(block):
    # Secondary check only. The author reviews text before public commit.
    if re.search(r'(?:LG|엘지)(?:전자|그룹)?(?:에서[는도]?|에선|의 경우|에 권|에 제안|가 해야|가 할|가 시험|가 검토)|당사에서|우리 회사|한국영업 AX 담당', block, re.I):
        raise ValueError('공개용 대본의 회사별 제안 및 독자 정보 검토 필요')
    lines, speakers = [], []
    for line in block.splitlines():
        m = re.fullmatch(r'\[([MF])\]\s*(\S.*)', line.strip())
        if not m or '://' in line:
            raise ValueError('화자 표시와 링크 확인')
        tag, body = m.groups()
        if speakers and speakers[-1] == tag:
            raise ValueError('한 화자의 대사는 한 줄로 묶어 주세요')
        speakers.append(tag)
        lines.append(VOICES[tag][0]+': '+body)
    if set(speakers) != set(VOICES):
        raise ValueError('기사마다 두 화자가 필요합니다')
    configs = [dict(speaker=name, voiceConfig=dict(prebuiltVoiceConfig=dict(voiceName=v)))
               for name,v in VOICES.values()]
    return dict(contents=[dict(parts=[dict(text=STYLE+'\n'.join(lines))])],
                generationConfig=dict(responseModalities=['AUDIO'],
                    speechConfig=dict(multiSpeakerVoiceConfig=dict(speakerVoiceConfigs=configs))))

def synth(body, key):
    model = os.getenv('GEMINI_TTS_MODEL','gemini-3.1-flash-tts-preview')
    if not re.fullmatch('[a-zA-Z0-9.-]+', model):
        raise ValueError('모델명 확인')
    url = f'https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent'
    req = request.Request(url, json.dumps(body).encode(),
                          {'Content-Type':'application/json','x-goog-api-key':key})
    for attempt in range(3):
        try:
            with request.urlopen(req,timeout=180) as response:
                candidate = json.load(response)['candidates'][0]
            break
        except error.HTTPError as exc:
            if attempt==2 or exc.code not in (429,500,502,503,504):
                raise RuntimeError(f'Gemini HTTP {exc.code}') from None
            time.sleep(5*(attempt+1))
    if candidate.get('finishReason') != 'STOP':
        raise ValueError('음성 생성 미완료')
    chunks = []
    for part in candidate['content']['parts']:
        if 'inlineData' not in part:
            continue
        data = part['inlineData']
        mime = data['mimeType'].lower()
        if not mime.startswith(('audio/l16','audio/pcm')) or 'rate=24000' not in mime:
            raise ValueError('24kHz PCM 형식 확인')
        chunks.append(base64.b64decode(data['data'],validate=True))
    pcm = b''.join(chunks)
    if len(pcm)<48000 or len(pcm)%2:
        raise ValueError('잘못된 오디오')
    return pcm

def render(source):
    key = os.getenv('GEMINI_API_KEY')
    if not key:
        raise SystemExit('GEMINI_API_KEY 미설정')
    bodies = [payload(s) for s in re.split(r'\n[ \t]*\n+',source.read_text(encoding='utf-8-sig').strip())]
    with tempfile.TemporaryDirectory(dir=source.parent) as tmp:
        folder = Path(tmp)
        with (folder/'all.pcm').open('wb') as f:
            for i,body in enumerate(bodies):
                if i:
                    f.write(bytes(21600))
                f.write(synth(body,key))
        def run(*args):
            subprocess.run(['ffmpeg','-v','error','-xerror',*args],cwd=tmp,check=True,
                           env={'PATH':os.environ['PATH']})
        run('-f','s16le','-ar','24000','-ac','1','-i','all.pcm','-af',
            'loudnorm=I=-16:TP=-1.5:LRA=9','-ar','24000','-b:a','96k','out.mp3')
        run('-i','out.mp3','-f','null','-')
        (folder/'out.mp3').replace(source.with_suffix('.mp3'))
        print(len(bodies),'articles',round((folder/'all.pcm').stat().st_size/48000),'seconds')

if __name__=='__main__':
    render(Path(sys.argv[1]))
