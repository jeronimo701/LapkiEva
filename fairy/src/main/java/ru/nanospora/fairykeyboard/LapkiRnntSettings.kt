package ru.nanospora.fairykeyboard

import android.content.Context
import androidx.compose.runtime.*
import com.product.ui.SettingsCells
import com.product.ui.SettingsInfoRow
import com.product.ui.SettingsLinkRow
import com.product.ui.SettingsOperationButton
import com.product.ui.SettingsSwitchRow
import kotlinx.coroutines.*

@Composable internal fun LapkiRnntSettings(context: Context) {
    val app=context.applicationContext
    val scope=rememberCoroutineScope()
    var base by remember { mutableStateOf(LapkiRnntStore.localReady(app,LapkiRnntStore.BASE_ID)) }
    var patch by remember { mutableStateOf(LapkiRnntStore.localReady(app,LapkiRnntStore.DEV_ID)) }
    var rnnt by remember { mutableStateOf(LapkiRnntStore.normal(app)) }
    var it by remember { mutableStateOf(LapkiRnntStore.it(app)) }
    var status by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(Unit) {
        while(isActive) {
            val state=withContext(Dispatchers.IO) {
                LapkiRnntStore.refreshShared(app,true)
                Pair(LapkiRnntStore.available(app,LapkiRnntStore.BASE_ID),LapkiRnntStore.available(app,LapkiRnntStore.DEV_ID))
            }
            base=state.first; patch=state.second
            if ((!base || !patch) && LapkiRnntStore.it(app)) {
                LapkiRnntStore.selectIt(app,false)
                status="IT-патч больше недоступен. Включите его снова после установки."
            }
            rnnt=LapkiRnntStore.normal(app); it=LapkiRnntStore.it(app)
            delay(2000)
        }
    }
    fun download(id:String) {
        if(downloading!=null)return
        downloading=id; progress=0; status=""
        job=scope.launch {
            val running=currentCoroutineContext()
            try {
                withContext(Dispatchers.IO) {
                    LapkiRnntStore.download(app,id,{!running.isActive},{v -> if(running.isActive) scope.launch { progress=v }})
                }
                base=LapkiRnntStore.available(app,LapkiRnntStore.BASE_ID)
                patch=LapkiRnntStore.available(app,LapkiRnntStore.DEV_ID)
                status="Модель проверена и готова."
            } catch (e: CancellationException) { throw e }
              catch(e: Exception) { status="Загрузка не завершена. Проверьте интернет и свободное место, затем повторите." }
            finally { downloading=null }
        }
    }
    SettingsCells(5,title="Модель распознавания") { index ->
        when(index) {
            0 -> SettingsLinkRow(title="GigaAM v4 CTC / прежние модели",summary=if(!rnnt)"Выбрана (обычная модель)" else "Обычный режим, проверенная модель",onClick={LapkiRnntStore.selectNormal(app,false);rnnt=false;it=false})
            1 -> SettingsLinkRow(title="GigaAM v4 RNNT",summary=if(rnnt)"Выбрана" else if(base)"Готова к выбору" else "Нужна загрузка — 238 МиБ",onClick={if(base){LapkiRnntStore.selectNormal(app,true);rnnt=true;it=false}else status="Сначала загрузите базовую RNNT."})
            2 -> SettingsOperationButton(title=if(LapkiRnntStore.localReady(app,LapkiRnntStore.BASE_ID))"Переустановить RNNT" else "Скачать RNNT в Лапки · 249,4 МБ",summary=if(base && !LapkiRnntStore.localReady(app,LapkiRnntStore.BASE_ID))"Готова в Мешочке, можно использовать без загрузки в Лапки." else "Одна база и общий энкодер для RNNT и IT",onClick={download(LapkiRnntStore.BASE_ID)})
            3 -> SettingsOperationButton(title=if(LapkiRnntStore.localReady(app,LapkiRnntStore.DEV_ID))"Переустановить IT-патч" else "Скачать GigaAM-Dev (IT) в Лапки · 6,4 МБ",summary=if(patch && !LapkiRnntStore.localReady(app,LapkiRnntStore.DEV_ID))"Готов в Мешочке, можно использовать без загрузки в Лапки." else "Только дополнительный декодер, без копии энкодера",onClick={if(base)download(LapkiRnntStore.DEV_ID) else status="Сначала загрузите RNNT."})
            4 -> SettingsSwitchRow(title="GigaAM-Dev (IT)",summary=if(!rnnt)"Доступен только при выбранной RNNT" else if(!patch)"Нужен IT-патч" else "Технические термины. Включается вручную.",checked=it&&rnnt&&base&&patch,enabled=rnnt&&base&&patch,onCheckedChange={on -> LapkiRnntStore.selectIt(app,on);it=on})
        }
    }
    if(downloading!=null) SettingsCells(2) { index ->
        if(index==0)SettingsInfoRow(title="Загрузка: $progress%",summary="Проверка SHA-256 перед установкой.")
        else SettingsOperationButton(title="Отменить",outlined=true,onClick={job?.cancel()})
    }
    if(status.isNotEmpty()) SettingsCells(1) { SettingsInfoRow(title=status) }
}
