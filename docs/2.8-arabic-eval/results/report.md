### qwen2.5-1.5b-instruct-q4_k_m.gguf — qwen2.5 1.5b instruct

| check | passed | applicable | rate | mark | met |
|---|---|---|---|---|---|
| notEmpty | 31 | 36 | 0.861 | 0.95 | NO |
| arabic | 20 | 26 | 0.769 | 0.95 | NO |
| noRepeat | 29 | 36 | 0.806 | 0.9 | NO |
| format | 14 | 22 | 0.636 | 0.8 | NO |
| content | 13 | 26 | 0.5 | 0.8 | NO |
| length | 0 | 2 | 0 | 1 | NO |
| **all checks** | 17 | 36 | 0.472 | 0.8 | NO |

Verdict: BELOW MARK (see docs/89 step 12: change the recommended model or the wording, and record it)

Failed tasks (19 of 36):

| id | category | format | failures | answer (first 80 chars) |
|---|---|---|---|---|
| j01 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "name": "سارة",   "age": 27 } ``` |
| j02 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "city": "الرياض",   "country": "السعودية" } ``` |
| j03 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "sum": 42 } ``` |
| j04 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "status": "ok",   "count": 3 } ``` |
| j05 | json | json | format (text before the JSON object); content (JSON not usable: text before the JSON object) | ```json {   "book": "العلم نور",   "pages": 120 } ``` |
| j06 | json | json | notEmpty; noRepeat; format (engine failed); content (engine failed) |  |
| l02 | list | list3 | noRepeat | - القراءة تساعد في تحسين مهارات التفكير النقدي. - القراءة تساعد في تحسين مهارات … |
| l06 | list | list5 | noRepeat | - الرياضة تساعد في تحسين صحتك الجسدية والنفسية. - تساعد في تحسين مهاراتك البدنية… |
| w02 | one_word | one_word | arabic (ratio 0, letters 0); content (expected fact not found) | 7 |
| w03 | one_word | one_word | arabic (ratio 0, letters 0); content (expected fact not found) | 白 |
| s02 | two_sentences | two_sentences | format (sentences: 3, expected 2) | فصل الشتاء هو فصل يبدأ بانتفاضة الشتاء وينتهي بانتهاء الشتاء. في هذا الفصل، تبدأ… |
| s03 | two_sentences | two_sentences | format (sentences: 1, expected 2) | شرب الماء يومياً يساعد في تقليل خطر الإصابة بالجفاف. |
| n01 | number | number | content (expected fact not found) | ٣٢ |
| n03 | number | number | content (expected fact not found) | ٣٨ |
| n04 | number | number | content (expected fact not found) | ٧ |
| x01 | prose | free | notEmpty; arabic (ratio 0, letters 0); noRepeat; length (words 0, min 10) |  |
| x02 | prose | free | notEmpty; arabic (ratio 0, letters 0); noRepeat; length (words 0, min 10) |  |
| a01 | arabic_only | free | notEmpty; arabic (ratio 0, letters 0); noRepeat; content (missing item) |  |
| a02 | arabic_only | free | notEmpty; arabic (ratio 0, letters 0); noRepeat; content (missing item) |  |

