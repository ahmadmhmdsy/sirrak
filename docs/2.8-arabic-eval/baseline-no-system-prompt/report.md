### qwen2.5-0.5b-instruct-q4_k_m.gguf — qwen2.5 0.5b instruct

| check | passed | applicable | rate | mark | met |
|---|---|---|---|---|---|
| notEmpty | 36 | 36 | 1 | 0.95 | yes |
| arabic | 24 | 26 | 0.923 | 0.95 | NO |
| noRepeat | 30 | 36 | 0.833 | 0.9 | NO |
| format | 11 | 22 | 0.5 | 0.8 | NO |
| content | 8 | 26 | 0.308 | 0.8 | NO |
| length | 2 | 2 | 1 | 1 | yes |
| **all checks** | 10 | 36 | 0.278 | 0.8 | NO |

Verdict: BELOW MARK (see docs/89 step 12: change the recommended model or the wording, and record it)

Failed tasks (26 of 36):

| id | category | format | failures | answer (first 80 chars) |
|---|---|---|---|---|
| p02 | passage | free | content (expected fact not found) | 45 دقيقة |
| p03 | passage | free | content (expected fact not found) | السؤال: في أي ساعة يتوقف القطار في محطة بغداد؟ |
| p07 | passage | free | content (expected fact not found) | السؤال: متى ينتهي الدوام في المكتبة؟ |
| j01 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "name": "سارة",   "age": 38 } ``` |
| j02 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "city": "الرياض",   "country": "السعودية" } ``` |
| j03 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "sum": 18 + 35 } ``` |
| j04 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "status": "ok",   "count": 3 } ``` |
| j05 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "book": "العلم نور",   "pages": 120 } ``` |
| j06 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "day": "السبت",   "time": "صباحًا" } ``` |
| l01 | list | list3 | noRepeat; format (items: 1, expected 3) | - تدريبات القوة - تحسين القدرة على التحمل والقوة - تحسين القدرة على التحمل والقو… |
| l02 | list | list3 | noRepeat | - القراءة تساعد على تطوير مهارات التفكير النقدي. - تساعد على تطوير مهارات التعبي… |
| l04 | list | list3 | noRepeat | - تجنب استخدام الأجهزة الكهربائية المعدة للعمل دون الكهرباء. - تجنب استخدام الأج… |
| l05 | list | list3 | arabic (ratio 0, letters 0); content (list item not from the asked set: 15-04-2023) | - 13-04-2023 - 14-04-2023 - 15-04-2023 |
| l06 | list | list5 | noRepeat | - تحسين التركيز والتركيز على الأهداف - تقليل التوتر والتركيز على الأهداف - تحسين… |
| w01 | one_word | one_word | content (expected fact not found) | يابانيا |
| w02 | one_word | one_word | arabic (ratio 0, letters 0); content (expected fact not found) | 14 |
| w03 | one_word | one_word | content (expected fact not found) | أبيض |
| s01 | two_sentences | two_sentences | format (sentences: 6, expected 2) | النوم يساعد في: - الحفاظ على صحة القلب وال corazón - تحسين الصحة العقلية والنفسي… |
| s02 | two_sentences | two_sentences | format (sentences: 1, expected 2) | في فصل الشتاء، تبدأ الأشجار بالورود، وتبدأ الحشرات بالنمو، وتبدأ الطيور بالغروب. |
| s03 | two_sentences | two_sentences | noRepeat; format (sentences: 4, expected 2) | 1. تناول الماء يساعد في تحسين صحة القلب و改善 صحة القلب. 2. تناول الماء يساعد في ت… |
| n01 | number | number | content (expected fact not found) | 59 |
| n02 | number | number | content (expected fact not found) | 98 |
| n03 | number | number | format (not a single number: 13ريالا); content (expected fact not found) | 13 ريالًا |
| n04 | number | number | content (expected fact not found) | 7 |
| x01 | prose | free | noRepeat | يحسن المشي على صحة القلب لأنه يساعد في تقوية القلب وتحسين صحة القلب، حيث يساعد ف… |
| a02 | arabic_only | free | content (expected fact not found) | عدد أركان الإسلام هو 11. |

