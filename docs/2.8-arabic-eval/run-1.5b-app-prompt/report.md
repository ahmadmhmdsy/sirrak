### qwen2.5-1.5b-instruct-q4_k_m.gguf — qwen2.5 1.5b instruct

| check | passed | applicable | rate | mark | met |
|---|---|---|---|---|---|
| notEmpty | 33 | 36 | 0.917 | 0.95 | NO |
| arabic | 24 | 26 | 0.923 | 0.95 | NO |
| noRepeat | 31 | 36 | 0.861 | 0.9 | NO |
| format | 15 | 22 | 0.682 | 0.8 | NO |
| content | 12 | 26 | 0.462 | 0.8 | NO |
| length | 2 | 2 | 1 | 1 | yes |
| **all checks** | 19 | 36 | 0.528 | 0.8 | NO |

Verdict: BELOW MARK (see docs/89 step 12: change the recommended model or the wording, and record it)

Failed tasks (17 of 36):

| id | category | format | failures | answer (first 80 chars) |
|---|---|---|---|---|
| p09 | passage | free | content (expected fact not found) | تبلغ |
| j01 | json | json | notEmpty; noRepeat; format (engine failed); content (engine failed) |  |
| j02 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "city": "الرياض",   "country": "السعودية" } ``` |
| j03 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "sum": 42 } ``` |
| j04 | json | json | notEmpty; noRepeat; format (engine failed); content (engine failed) |  |
| j05 | json | json | notEmpty; noRepeat; format (engine failed); content (engine failed) |  |
| j06 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "day": "السبت",   "time": "صباحًا" } ``` |
| l02 | list | list3 | noRepeat | - القراءة تساعد في تحسين مهارات التفكير النقدي. - القراءة تساعد في تحسين مهارات … |
| w02 | one_word | one_word | arabic (ratio 0, letters 0); content (expected fact not found) | 7 |
| w03 | one_word | one_word | arabic (ratio 0, letters 0); content (expected fact not found) | 白 |
| s01 | two_sentences | two_sentences | format (sentences: 1, expected 2) | النوم يساعد في تحسين الذاكرة وزيادة التركيز. |
| n01 | number | number | content (expected fact not found) | ٣٢ |
| n02 | number | number | content (expected fact not found) | ٨٧ |
| n03 | number | number | content (expected fact not found) | ٣٨ |
| n04 | number | number | content (expected fact not found) | ٧ |
| x01 | prose | free | noRepeat | المشي يساعد على صحة القلب من خلال عدة نقاط:  1. **تقليل الضغط**: المشي يقلل من ا… |
| a02 | arabic_only | free | content (expected fact not found) | الarkan في الإسلام هي:  1. الإسلام 2. الطهارة 3. الصلاة 4. الزكاة 5. الصيام 6. ا… |

