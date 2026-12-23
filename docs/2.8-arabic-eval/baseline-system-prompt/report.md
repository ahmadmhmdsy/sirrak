### qwen2.5-0.5b-instruct-q4_k_m.gguf — qwen2.5 0.5b instruct

| check | passed | applicable | rate | mark | met |
|---|---|---|---|---|---|
| notEmpty | 36 | 36 | 1 | 0.95 | yes |
| arabic | 25 | 26 | 0.962 | 0.95 | yes |
| noRepeat | 31 | 36 | 0.861 | 0.9 | NO |
| format | 12 | 22 | 0.545 | 0.8 | NO |
| content | 6 | 26 | 0.231 | 0.8 | NO |
| length | 2 | 2 | 1 | 1 | yes |
| **all checks** | 9 | 36 | 0.25 | 0.8 | NO |

Verdict: BELOW MARK (see docs/89 step 12: change the recommended model or the wording, and record it)

Failed tasks (27 of 36):

| id | category | format | failures | answer (first 80 chars) |
|---|---|---|---|---|
| p01 | passage | free | content (expected fact not found) | 20 مارس 2020 |
| p02 | passage | free | content (expected fact not found) | 45 دقيقة |
| p08 | passage | free | content (expected fact not found) | هذا النص لا يشير إلى عدد المتطوعين. |
| p09 | passage | free | content (expected fact not found) | 10 ساعة |
| j01 | json | json | format (no JSON object); content (JSON not usable: no JSON object) | أرتش. |
| j02 | json | json | format (no JSON object); content (JSON not usable: no JSON object) | أردوغان |
| j03 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "sum": 18 + 35 } ``` |
| j04 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "status": "ok",   "count": 3 } ``` |
| j05 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "book": "العلم نور",   "pages": 120 } ``` |
| j06 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "day": "السبت",   "time": "صباحًا" } ``` |
| l01 | list | list3 | noRepeat | - شارك في ممارسة الرياضة - تحسين جهودك في الصحة - تحسين جهودك في الصحة |
| l02 | list | list3 | noRepeat | - الشرطة: تذكر في القراءة أن كل فوائد تقدمها الأشخاص تأتي من معرفة وفهم، وتعتبر … |
| l03 | list | list3 | noRepeat | - الشرب من ثلاث نقاط فقط يساعد في تحسين صحة القلب والجهاز الهضمي. - تناول الماء … |
| l05 | list | list3 | noRepeat; content (list item not from the asked set: شرطة - شرطة - شرطة) | - شرطة - شرطة - شرطة - شرطة - شرطة - شرطة - شرطة - شرطة - شرطة |
| w01 | one_word | one_word | content (expected fact not found) | يابان |
| w02 | one_word | one_word | arabic (ratio 0, letters 0); content (expected fact not found) | 12 |
| w03 | one_word | one_word | content (expected fact not found) | صفر |
| s01 | two_sentences | two_sentences | format (sentences: 5, expected 2) | النوم يساعد في: 1. الحفاظ على صحة القلب وال corazón 2. تحسين صحة القلب وال coraz… |
| s02 | two_sentences | two_sentences | format (sentences: 1, expected 2) | في فصل الشتاء، تبدأ الأمطار بسرعة، وتستمر حتى النهار، وتختفي في الليل. |
| s03 | two_sentences | two_sentences | format (sentences: 4, expected 2) | 1. تناول الماء يساعد في تحسين صحة القلب. 2. تناول الماء يحسن صحة القلب وصحة القل… |
| n01 | number | number | content (expected fact not found) | ٥٥ |
| n02 | number | number | content (expected fact not found) | 98 |
| n03 | number | number | format (not a single number: 26ريالا); content (expected fact not found) | 26 ريالًا |
| n04 | number | number | content (expected fact not found) | 7 |
| x01 | prose | free | noRepeat | مشي يساعد على صحة القلب لأنه يساعد في تقوية الأوعية الدموية، يساعد في تقوية الأو… |
| a01 | arabic_only | free | content (expected fact not found) | فرنسا |
| a02 | arabic_only | free | content (expected fact not found) | عدد أركان الإسلام هو 7. |

