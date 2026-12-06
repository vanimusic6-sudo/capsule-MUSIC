# Capsule Local Translator (experimental)

Independent Android application. It exposes a small, signature-protected local IPC protocol
for English-to-Russian translation. It does not link to Capsule MUSIC or contain GPL-derived
application code. Its original source is Apache-2.0. The Google ML Kit SDK and downloadable
models are governed by Google's own terms, not Apache-2.0.

- https://developers.google.com/ml-kit/terms
- https://developers.google.com/ml-kit/language/translation/translation-terms
- https://cloud.google.com/translate/attribution
- https://cloud.google.com/translate/docs

Translation is powered by Google Translate, via ML Kit's on-device API.
After explicit model installation, lyric text is processed locally. Google states that ML Kit
may contact its servers for updates, model delivery, compatibility information and usage/performance
metrics; Google states that input text and translation output are not transmitted to its servers.

This is a DEV/TEST-only experiment. Before any public release, review redistribution and
attribution requirements, including the official Google attribution graphic.
No affiliation or endorsement is implied.

THIS SERVICE MAY CONTAIN TRANSLATIONS POWERED BY GOOGLE. GOOGLE DISCLAIMS ALL WARRANTIES
RELATED TO THE TRANSLATIONS, EXPRESS OR IMPLIED, INCLUDING ANY WARRANTIES OF ACCURACY,
RELIABILITY, AND ANY IMPLIED WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE
AND NONINFRINGEMENT.
