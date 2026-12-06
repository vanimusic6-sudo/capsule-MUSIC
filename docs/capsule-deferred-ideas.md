# Deferred Capsule Music ideas

Do not integrate these while audio/video/download reliability is the priority.

## Capsule Original
- Investigate detection of censored recordings by comparing aligned lyric variants across independent providers, including masked, omitted, or substituted words. Treat dictionary matches as hypotheses, not proof.
- Earlier experiments found clean flags and duration unreliable, and no comprehensive catalogue of censored recordings.
- Validate against recording-specific captions and short audio comparisons where available. Lyrics alone cannot establish recording censorship.
- Only consider available, matching recordings; no silent replacement with a remix or cover. Keep the lookup off the playback critical path. Cache findings with confidence and provenance. Start with an isolated evaluation before integration.

## Capsule Translate
- Deferred experiment: compact offline EN-to-RU lyric translation, distillation of a stronger teacher, target 30–50 MB weights, CPU inference, evaluate contextual lyrics, idioms, slang, thermal behavior and licensing before integration.
