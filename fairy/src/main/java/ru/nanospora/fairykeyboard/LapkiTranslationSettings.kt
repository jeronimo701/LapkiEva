// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.product.ui.*
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.ui.GoogleBadgePolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.ComponentActivity
import java.util.Locale

@Composable internal fun LapkiTranslationSettings(context: Context) {
    var engine by remember { mutableStateOf(LapkiTranslation.engine(context)) }
    var provider by remember { mutableStateOf(LapkiTranslation.provider(context)) }
    var wifi by remember(provider) { mutableStateOf(LapkiTranslation.wifi(context,provider)) }
    var split by remember { mutableStateOf(LapkiTranslation.splitLongText(context)) }
    var badge by remember { mutableStateOf(GoogleBadgePolicy.normalize(Appearance.prefs(context).getString(GoogleBadgePolicy.KEY, GoogleBadgePolicy.AUTO))) }
    var chooseBadge by remember { mutableStateOf(false) }
    var confirmDelete by remember(provider) { mutableStateOf(false) }
    var confirmCancel by remember(provider) { mutableStateOf(false) }
    fun badgeLabel(value:String)=when(value){GoogleBadgePolicy.GREY->"Серый (#4)";GoogleBadgePolicy.WHITE->"Белый (#6)";else->"Авто"}
    fun mb(bytes:Long)=String.format(Locale.getDefault(),"%.1f МБ",bytes/1_000_000.0)
    val status by key(provider){LapkiTranslation.states(provider).collectAsState()}
    val peer=status.status
    val external=engine==TranslationEnginePolicy.EXTERNAL
    val owner=context as? ComponentActivity
    var visible by remember { mutableStateOf(owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true) }
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver{_,_->visible=owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true}
        owner?.lifecycle?.addObserver(observer)
        onDispose{owner?.lifecycle?.removeObserver(observer)}
    }
    LaunchedEffect(engine,visible,provider) {
        if(engine==TranslationEnginePolicy.EXTERNAL&&visible)
            while(isActive){LapkiTranslation.refresh(context);delay(1500L)}
    }
    val busy=peer.busy || status.mutation
    val ready=status.ready
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SettingsSection(title="Переводчик · Движок") {
            SettingsInfoRow(title="Выберите движок",summary="Переход только вручную. Компоненты хранят собственные языковые пакеты.")
            SettingsRadioRow(title="Qwen",summary="Требуется доступная модель Qwen в Мешочке или Тени Евы.",
                selected=!external,onClick={
                    engine=TranslationEnginePolicy.QWEN
                    LapkiTranslation.select(context,engine)
                    confirmDelete=false;confirmCancel=false
                })
            for(option in TranslatorBridgePolicy.Provider.values()){
                val previous by key(option){LapkiTranslation.states(option).collectAsState()}
                val installed=EvaTranslatorBridge.installed(context,option)
                val detail=if(!installed)"Не установлен" else if(previous.status.checked&&previous.ready)"Пакет был готов" else "Установлен · пакет нужно проверить"
                SettingsRadioRow(title=option.label,summary="На базе Google ML Kit · $detail",
                    selected=external&&provider==option,onClick={
                        engine=TranslationEnginePolicy.EXTERNAL
                        LapkiTranslation.select(context,engine)
                        provider=option
                        LapkiTranslation.selectProvider(context,option)
                    })
            }
            if(external) {
                SettingsInfoRow(title=provider.label,summary=when {
                    status.refreshing&&!peer.checked->"Проверяем отдельное приложение…"
                    !peer.trusted->LapkiTranslation.describe(peer.error)
                    peer.unsupported->"Поставщик не подтвердил статус; управляйте пакетами в отдельном окне."
                    !peer.checked&&peer.error!=null->LapkiTranslation.describe(peer.error)
                    else->"Подпись проверена · версия "+peer.version.orEmpty()
                })
                if(peer.installed==false&&peer.error=="missing_provider")SettingsInfoRow(title="Установка компонента",summary="Скачайте официальный APK; после проверки Android запросит разрешение и подтверждение установки.")
                SettingsOperationButton(title=if(peer.installed==true)"Проверить обновление "+provider.label else "Скачать "+provider.label,
                    onClick={ComponentInstallActivity.open(context,if(provider==TranslatorBridgePolicy.Provider.BAG)ComponentReleasePolicy.Component.BAG else ComponentReleasePolicy.Component.TRANSLATOR)})
                if(peer.trusted)SettingsOperationButton(title="Открыть "+provider.label,outlined=true,onClick={
                    if(!LapkiTranslation.openComponent(context))android.widget.Toast.makeText(context,"Не удалось открыть доверенный компонент",android.widget.Toast.LENGTH_SHORT).show()
                })
            }
        }
        if(external) {
            SettingsSection(title="Языковые пакеты") {
                SettingsInfoRow(title="Английский", trailing={SettingsStatusChip(if(peer.checked&&peer.readyEn)"Готов" else "Не проверен",peer.checked&&peer.readyEn)})
                val stateLabel=when {
                    status.mutation->"Запрос"
                    !peer.checked->"Не проверен"
                    ready->"Готов"
                    peer.state=="paused"->"Пауза"
                    peer.state=="stalled"->"Без прогресса"
                    peer.state=="cancelling"->"Отмена"
                    peer.state=="checking"->"Проверка"
                    peer.state=="downloading"->"Загрузка"
                    peer.state=="error"->"Ошибка"
                    else->"Нет пакета"
                }
                SettingsInfoRow(title="Русский (~30 МБ)",summary=when {
                    status.mutation->"Ожидаем подтверждение операции…"
                    ready->"Пакет готов. Перевод работает офлайн."
                    !peer.checked->"Состояние не подтверждено."
                    else->peer.message?.takeIf{it.isNotBlank()} ?: if(peer.error!=null)LapkiTranslation.describe(peer.error) else null
                },trailing={SettingsStatusChip(stateLabel,ready)})
                if(peer.checked&&peer.state in setOf("downloading","paused","stalled","checking","cancelling")&&!peer.ready) {
                    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        if(peer.total>0&&peer.bytes>=0) {
                            val fraction=(peer.bytes.toDouble()/peer.total).coerceIn(0.0,1.0).toFloat()
                            LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth())
                            Text("${(fraction*100).toInt()}% · ${mb(peer.bytes)} / ${mb(peer.total)}",style=MaterialTheme.typography.bodySmall)
                        }else{
                            LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
                            Text(if(peer.bytes>=0)"Получено "+mb(peer.bytes)+" · общий объём неизвестен" else "Ожидаем данные о размере загрузки",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                SettingsSwitchRow(title="Скачивать только по Wi-Fi",
                    summary="Для следующего запроса выбранного компонента. Если выключено, разрешена мобильная сеть. Изменение не перезапускает текущую загрузку.",
                    checked=wifi,onCheckedChange={wifi=it;LapkiTranslation.wifi(context,it,provider)})
                if(peer.busy&&peer.wifiOnly!=null)SettingsInfoRow(title=if(peer.wifiOnly==true)"Текущая загрузка: только Wi-Fi" else "Текущая загрузка: Wi-Fi или мобильная сеть",
                    summary=if(peer.wifiOnly!=wifi)"Новая настройка действует после безопасной отмены и новой попытки." else null)
                if(peer.state in setOf("paused","stalled","error"))SettingsInfoRow(title="Если пакет не загружается",summary="Попробуйте другую сеть или VPN для всего устройства. После установки VPN не нужен.")
                if(!status.notice.isNullOrBlank() && status.notice!=peer.message && !status.mutation)
                    SettingsInfoRow(title="Состояние операции",summary=status.notice)
                if(TranslatorBridgePolicy.downloadable(peer.checked,peer.ready,peer.state,status.mutation))
                    SettingsOperationButton(title="Скачать русский пакет",onClick={LapkiTranslation.download(context)})
                if(TranslatorBridgePolicy.cancellable(peer.checked,peer.ready,peer.state,status.mutation))
                    SettingsOperationButton(title="Отменить загрузку",outlined=true,onClick={confirmCancel=true})
                if(TranslatorBridgePolicy.deletable(peer.checked,peer.ready,peer.state,status.mutation,true))
                    SettingsOperationButton(title="Удалить русский пакет",outlined=true,onClick={confirmDelete=true})
                SettingsOperationButton(title="Проверить компонент и пакеты",outlined=true,enabled=!status.mutation,
                    disabledReason="Операция ещё выполняется",onClick={LapkiTranslation.refresh(context)})
            }
            SettingsSection(title="Настройки перевода") {
                SettingsSwitchRow(title="Разбивать длинный текст на части",
                    summary=if(split)"Включено: длинный текст переводится частями." else "Выключено: целый безопасный фрагмент вместе с абзацами. При ошибке исходник сохранится; разбивка не включится автоматически.",
                    checked=split,onCheckedChange={split=it;LapkiTranslation.splitLongText(context,it)})
                SettingsLinkRow(title="Значок Google Translate",value=badgeLabel(badge),
                    summary="Без фона. Если выбранный вариант плохо различим, автоматически используется более контрастный значок.",onClick={chooseBadge=true})
                SettingsInfoRow(title="Конфиденциальность",summary="Текст передаётся только локальному доверенному приложению. SDK компонента может отправлять диагностические данные.")
                Text("Выбранный компонент использует Google Translate для автоматического перевода на устройстве. Машинный перевод может быть неточным; Google не гарантирует точность, надёжность и пригодность перевода. Сведения о диагностике: https://developers.google.com/ml-kit/android-data-disclosure • Справка: https://developers.google.com/ml-kit/language/translation/",
                    style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp))
            }
            SettingsSection(title="Проверка переводчика") {
                key(provider){MlKitBenchmarkSettings(context,ready&&!busy,provider)}
                SettingsOperationButton(title="Копировать состояние",outlined=true,onClick={
                    val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(provider.label,listOfNotNull(provider.label,peer.state,peer.error,peer.message,status.notice).joinToString("\n")))
                })
            }
        }
    }
    if(external&&confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text("Удалить русский пакет?")},
        text={Text(provider.label+": удаление только его языкового пакета. Само приложение и пакет второго компонента останутся.")},
        dismissButton={OutlinedButton(onClick={confirmDelete=false}){Text("Назад")}},
        confirmButton={Button(onClick={confirmDelete=false;LapkiTranslation.delete(context,true)}){Text("Удалить")}})
    if(external&&confirmCancel)AlertDialog(onDismissRequest={confirmCancel=false},title={Text("Отменить загрузку?")},
        text={Text("Компонент остановит только безопасно определённый незавершённый запрос. Если это невозможно, загрузка не будет объявлена отменённой.")},
        dismissButton={OutlinedButton(onClick={confirmCancel=false}){Text("Назад")}},
        confirmButton={Button(onClick={confirmCancel=false;LapkiTranslation.cancelDownload(context)}){Text("Отменить")}})
    if(external&&chooseBadge)AlertDialog(onDismissRequest={chooseBadge=false},title={Text("Значок Google Translate")},
        text={Column {
            for(option in listOf(GoogleBadgePolicy.AUTO,GoogleBadgePolicy.GREY,GoogleBadgePolicy.WHITE)){
                SettingsRadioRow(title=badgeLabel(option),selected=badge==option,onClick={
                    badge=option;Appearance.prefs(context).edit().putString(GoogleBadgePolicy.KEY,option).apply();chooseBadge=false
                })
            }
        }},confirmButton={TextButton(onClick={chooseBadge=false}){Text("Закрыть")}})
}
