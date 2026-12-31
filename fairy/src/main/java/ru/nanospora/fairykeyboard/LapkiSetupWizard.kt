// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.product.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import ru.govorun.keyboard.SetupActivity
import java.util.Locale

internal class LapkiSetupProgress(private val context: Context) {
    private val prefs = context.getSharedPreferences("lapki_setup_wizard_v1", Context.MODE_PRIVATE)
    fun step() = LapkiSetupPolicy.normalize(prefs.getInt("step", 0))
    fun shouldOpen(directEntry: Boolean): Boolean {
        val fresh = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)
        return LapkiSetupPolicy.autoOpen(fresh, prefs.getBoolean("seen",false), prefs.getBoolean("active",false), directEntry)
    }
    fun open() { prefs.edit().putBoolean("seen",true).putBoolean("active",true).apply() }
    fun move(step: Int) { prefs.edit().putInt("step",LapkiSetupPolicy.normalize(step)).apply() }
    fun close(done: Boolean) {
        val edit = prefs.edit().putBoolean("seen",true).putBoolean("active",false)
        if (done) edit.putBoolean("completed",true).putInt("step",0)
        edit.apply()
    }
}

private val wizardTitles = listOf("Подключение и разрешения", "Хранение моделей", "Диктовка", "Переводчик", "Внешний вид", "Готово")

@Composable internal fun LapkiSetupWizard(
    context: Context, step: Int, keyboardEnabled: Boolean, keyboardSelected: Boolean,
    micAllowed: Boolean, notificationsAllowed: Boolean, bagAvailability: Boolean?,
    directTextStatus: String, bagResolving: Boolean, enableKeyboard: () -> Unit,
    chooseKeyboard: () -> Unit, allowMic: () -> Unit, allowNotifications: () -> Unit,
    downloadBag: () -> Unit, back: () -> Unit, next: () -> Unit, skip: () -> Unit, close: () -> Unit,
) {
    val app=context.applicationContext
    val current=LapkiSetupPolicy.normalize(step)
    val focus=remember{FocusRequester()}
    val keyboard=LocalSoftwareKeyboardController.current
    var trial by rememberSaveable{mutableStateOf("")}
    val scroll=rememberScrollState()
    LaunchedEffect(current){scroll.scrollTo(0)}
    ProductScaffold(title="Мастер настройки · ${current+1}/6", onBack=close) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).imePadding().padding(horizontal=12.dp)) {
            LinearProgressIndicator(progress={ (current+1)/6f },modifier=Modifier.fillMaxWidth())
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(vertical=12.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                Text(wizardTitles[current],style=MaterialTheme.typography.headlineSmall)
                Text("Настройка необязательна. Можно пропустить любой шаг и вернуться позже.",
                    style=MaterialTheme.typography.bodySmall)
                when(current){
                    0 -> SettingsSection(title="Клавиатура Android") {
                        SettingsInfoRow(title=if(keyboardSelected)"Лапки выбраны" else if(keyboardEnabled)"Лапки включены" else "Лапки не включены",
                            summary="Включите клавиатуру в системном списке, затем выберите её для ввода.")
                        SettingsOperationButton(title=if(keyboardEnabled)"Список клавиатур Android" else "Включить Лапки",onClick=enableKeyboard)
                        SettingsOperationButton(title="Выбрать клавиатуру",enabled=keyboardEnabled,disabledReason="Сначала включите Лапки в Android",onClick=chooseKeyboard)
                        SettingsInfoRow(title="Микрофон",summary=if(micAllowed)"Разрешён" else "Нужен только для диктовки")
                        if(!micAllowed)SettingsOperationButton(title="Разрешить микрофон",onClick=allowMic)
                        SettingsInfoRow(title="Уведомления",summary=if(notificationsAllowed)"Разрешены" else "Необязательны; показывают ход фоновой загрузки моделей")
                        if(!notificationsAllowed)SettingsOperationButton(title="Разрешить уведомления",onClick=allowNotifications)
                    }
                    1 -> WizardStorage(app,bagAvailability,bagResolving,downloadBag)
                    2 -> {
                        SettingsSection {
                            SettingsInfoRow(title="Рекомендуем GigaAM v4 RNNT + IT",summary="Основная модель RNNT; IT-декодер помогает с техническими терминами. CTC — альтернативный лёгкий режим, обычно быстрее; реальная скорость зависит от телефона. Скачивание и выбор только по нажатию.")
                        }
                        LapkiSpeechModelsSettings(context,bagAvailability,directTextStatus,downloadBag,wizardMode=true)
                    }
                    3 -> {
                        LapkiTranslationSettings(context)
                        SettingsSection {
                            SettingsOperationButton(title="Модели Qwen в Мешочке",summary=directTextStatus.ifBlank{"Открыть настройки модели или скачать Мешочек."},onClick={
                                val launch=context.packageManager.getLaunchIntentForPackage("ru.nanospora.evabag")
                                if(launch==null)downloadBag()
                                else runCatching{context.startActivity(launch)}.onFailure{
                                    android.widget.Toast.makeText(context,"Не удалось открыть Мешочек",android.widget.Toast.LENGTH_SHORT).show()
                                }
                            })
                        }
                    }
                    4 -> {
                        SettingsSection(title="Клавиатура под себя") {
                            SettingsInfoRow(title="Русский / English",summary="Переключение языка — штатной кнопкой языка в клавиатуре. Можно попробовать её в поле ниже.")
                            SettingsLinkRow(title="Внешний вид и размер",summary="Высота, шрифт, отступы и режим клавиатуры",onClick={
                                context.startActivity(SetupActivity.sectionIntent(context,SetupActivity.Section.APPEARANCE))
                            })
                            SettingsLinkRow(title="Тема и цвета",onClick={
                                context.startActivity(SetupActivity.sectionIntent(context,SetupActivity.Section.THEME))
                            })
                        }
                        VoiceMarkSettings()
                    }
                    5 -> SettingsSection(title="Настройка завершена") {
                        SettingsInfoRow(title="Клавиатура",summary=if(keyboardSelected)"Выбрана Лапки Евы" else "Можно включить и выбрать позже в настройках Android")
                        SettingsInfoRow(title="Микрофон",summary=if(micAllowed)"Разрешён" else "Можно разрешить при первом нажатии на микрофон")
                        SettingsInfoRow(title="Мастер можно открыть снова",summary="Все изменения уже сохранены. Пропущенные шаги не изменяли настройки.")
                    }
                }
            }
            HorizontalDivider()
            OutlinedButton(onClick={focus.requestFocus();keyboard?.show()},modifier=Modifier.align(Alignment.CenterHorizontally).heightIn(min=48.dp)){
                Text("Проверить клавиатуру")
            }
            OutlinedTextField(value=trial,onValueChange={trial=it.take(256)},label={Text("Введите любой пробный текст")},
                singleLine=true,keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),
                modifier=Modifier.fillMaxWidth().focusRequester(focus))
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top=4.dp,bottom=8.dp)) {
                val narrow=maxWidth<(350f*LocalDensity.current.fontScale).dp
                if(narrow)Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(onClick=back,modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Назад")}
                        OutlinedButton(onClick=skip,modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Пропустить")}
                    }
                    Button(onClick=next,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(if(current==LapkiSetupPolicy.LAST)"Готово" else "Далее")}
                } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    OutlinedButton(onClick=back,modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Назад")}
                    OutlinedButton(onClick=skip,modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Пропустить")}
                    Button(onClick=next,modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text(if(current==LapkiSetupPolicy.LAST)"Готово" else "Далее")}
                }
            }
        }
    }
}

@Composable private fun WizardStorage(app:Context,bagAvailability:Boolean?,bagResolving:Boolean,downloadBag:()->Unit) {
    var local by remember { mutableStateOf(SharedGiga.useLocalSpeech(app)) }
    var space by remember { mutableStateOf(app.filesDir.usableSpace) }
    var provider by remember { mutableStateOf(SharedGiga.providerInstalled(app)) }
    var locked by remember { mutableStateOf(false) }
    val work by SpeechDownloadWork.states.collectAsState()
    LaunchedEffect(bagAvailability,work.active) {
        while(isActive) {
            local=SharedGiga.useLocalSpeech(app)
            space=app.filesDir.usableSpace
            provider=SharedGiga.providerInstalled(app)
            locked=SharedGiga.busy()||work.active||LapkiSpeechDownload.active(app)>=0
            delay(1500)
        }
    }
    fun choose(useLocal:Boolean) {
        if(SharedGiga.busy() || SpeechDownloadWork.states.value.active || LapkiSpeechDownload.active(app)>=0)return
        SharedGiga.useLocalSpeech(app,useLocal);local=useLocal
    }
    SettingsSection(title="Где хранить модели") {
        SettingsInfoRow(title="Свободно на внутреннем накопителе",summary=String.format(Locale.forLanguageTag("ru"),"%.2f ГБ",space/1_000_000_000.0))
        SettingsInfoRow(title="По умолчанию",summary="Мешочек, если найден совместимый поставщик моделей, иначе Лапки. Явный выбор сохраняется; файлы не переносятся и не удаляются.")
        SettingsRadioRow(title="Мешочек Евы",selected=!local,
            summary=if(provider)"Совместимый поставщик найден; модели доступны другим совместимым приложениям." else "Мешочек не найден. Можно выбрать его сейчас и установить отдельно.",enabled=!locked,onClick={choose(false)})
        SettingsRadioRow(title="В Лапках",selected=local,summary="Модели будут храниться отдельно внутри Лапок.",enabled=!locked,onClick={choose(true)})
        if(!provider&&!local) SettingsOperationButton(title=if(bagResolving)"Проверяем релиз GitHub…" else "Скачать последний Мешочек",
            summary="Официальный APK скачивается и проверяется в Лапках. Установку подтвердит Android; при необходимости разрешите установку из Лапок.",enabled=!bagResolving,onClick=downloadBag)
        if(locked) SettingsInfoRow(title="Загрузка или работа модели",summary="Смена места хранения доступна после завершения операции.")
    }
}
