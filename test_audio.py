import base64, io, json, os, subprocess, tempfile, unittest
from pathlib import Path
from unittest.mock import patch
import ax_audio as audio

class TestAudio(unittest.TestCase):
    def test_invalid(self):
        for text in ["[M] 혼자", "[M] 안녕\n[F] https://example.org"]:
            with self.assertRaises(ValueError):
                audio.payload(text)

    def test_two_articles(self):
        pcm = subprocess.check_output('ffmpeg -v error -f lavfi -i sine=duration=2 -ar 24000 -f s16le -'.split())
        def fake(req, timeout):
            config = json.loads(req.data)['generationConfig']['speechConfig']
            self.assertEqual(len(config['multiSpeakerVoiceConfig']['speakerVoiceConfigs']),2)
            part = dict(inlineData=dict(mimeType='audio/L16;codec=pcm;rate=24000',data=base64.b64encode(pcm).decode()))
            return io.BytesIO(json.dumps(dict(candidates=[dict(finishReason='STOP',content=dict(parts=[part]))])).encode())
        with tempfile.TemporaryDirectory() as folder, patch.dict(os.environ,GEMINI_API_KEY='mock'), patch.object(audio.request,'urlopen',side_effect=fake) as call:
            path = Path(folder)/'test.txt'
            path.write_text('\n\n'.join([Path('sample.txt').read_text().strip()]*2))
            audio.render(path)
            self.assertEqual(call.call_count,2)
            self.assertGreater(path.with_suffix('.mp3').stat().st_size,10000)

    def test_dialogue(self):
        with self.assertRaises(ValueError):
            audio.payload('[M] 하나\n[M] 둘\n[F] 셋')
        body = audio.payload('[F] 질문입니다.\n[M] 답변입니다.')
        configs = body['generationConfig']['speechConfig']['multiSpeakerVoiceConfig']['speakerVoiceConfigs']
        self.assertEqual({c['speaker']:c['voiceConfig']['prebuiltVoiceConfig']['voiceName'] for c in configs},
                         {'Jun':'Charon','Seo':'Laomedeia'})
        self.assertTrue(body['contents'][0]['parts'][0]['text'].endswith('Seo: 질문입니다.\nJun: 답변입니다.'))

    def test_public_script(self):
        with self.assertRaises(ValueError):
            audio.payload('[M] LG전자에서는 시험해 보세요.\n[F] 다음 소식입니다.')
        audio.payload('[M] LG전자가 실적을 발표했습니다.\n[F] 업계 평균과 비교해 볼까요?')
