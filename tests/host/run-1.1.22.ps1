param([string]$Root=(Split-Path (Split-Path $PSScriptRoot)))
$ErrorActionPreference='Stop'
$s=Join-Path $Root 'fairy/src/main/java/ru/nanospora/fairykeyboard'
$e=Join-Path $Root 'embedded-keyboard/src/main/java/ru/govorun/keyboard'
$test=Join-Path $Root 'tests/host'
$qa=Join-Path $Root 'qa-punctuation-local'
$out=Join-Path $qa 'classes'
New-Item -ItemType Directory -Force -Path $out | Out-Null
$sources=@('EditorInsertion.java','EditorHelpDocument.java','EditorExamples.java','DictationFinalPunctuation.java','DictationProfanity.java','DictationExpertRules.java','DictationSpacing.java','DictationDictionary.java','PersonalDictationCommands.java','LlmEditChunks.java','LlmEditPolicy.java','MlKitTranslationPlan.java','TranslationEnginePolicy.java','LlmEditPrompt.java','LongDictationPcm.java','QwenProgressLease.java','SpeechModelsPolicy.java','LapkiDictationSettings.java')|ForEach-Object{Join-Path $s $_}
$sources+=@('RecoveryTranscript.java','editor/AccidentalShiftPolicy.java','editor/SelectionWrapPolicy.java','ui/KaomojiAccordionLayout.java')|ForEach-Object{Join-Path $e $_}
$sources+=@(Get-ChildItem -LiteralPath $test -Filter '*.java' -Recurse -File|Select-Object -ExpandProperty FullName)
javac -encoding UTF-8 -d $out $sources
if($LASTEXITCODE -ne 0){throw 'javac failed'}
$fixture=Join-Path $qa 'synthetic-7-paragraphs.txt'
[IO.File]::WriteAllText($fixture,((1..7|ForEach-Object{"Synthetic paragraph number $_ has several words."}) -join ([string][char]10+[string][char]10)),[Text.UTF8Encoding]::new($false))
$runs=@(@('ru.nanospora.fairykeyboard.EditorToolbarTest',$Root),@('ru.nanospora.fairykeyboard.EditorHelpDocumentTest',$Root),@('ru.nanospora.fairykeyboard.EditorRulesTest'),@('ru.nanospora.fairykeyboard.DictationFinalPunctuationTest'),@('ru.nanospora.fairykeyboard.DictationPreferencesTest'),@('ru.nanospora.fairykeyboard.LlmEditChunksTest'),@('ru.nanospora.fairykeyboard.LlmParagraphTest',$fixture),@('ru.nanospora.fairykeyboard.LlmStylePolicyTest'),@('ru.nanospora.fairykeyboard.LongDictationRetryTest',$qa),@('ru.nanospora.fairykeyboard.QwenCustomStylePromptTest'),@('ru.nanospora.fairykeyboard.QwenProgressLeaseTest'),@('ShiftWrapPolicyTest'),@('ru.nanospora.fairykeyboard.SpeechModelsPolicyTest'),@('ru.govorun.keyboard.ui.KaomojiAccordionLayoutTest',(Join-Path $Root 'embedded-keyboard/src/main/assets/keyboard/kaomoji.tsv')))
foreach($run in $runs){& java '-Dfile.encoding=UTF-8' '-Djava.awt.headless=true' -cp $out @run;if($LASTEXITCODE -ne 0){throw ('Regression failed: '+$run[0])}}
