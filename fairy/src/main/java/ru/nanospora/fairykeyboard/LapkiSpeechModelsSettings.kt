// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import com.product.ui.SettingsCells
import com.product.ui.SettingsInfoRow
import com.product.ui.SettingsLinkRow
import com.product.ui.SettingsOperationButton
import com.product.ui.SettingsSwitchRow
import kotlinx.coroutines.*
import java.util.Locale

private data class DictationPack(val id:String,val title:String,val speech:SharedGiga.Speech?=null,val patch:Boolean=false) {
    val bytes get()=speech?.let { LapkiLocalSpeechStore.pack(it).installedBytes() } ?: LapkiRnntStore.installed(id)
    val transfer get()=speech?.let { LapkiLocalSpeechStore.pack(it).bytes() } ?: LapkiRnntStore.transfer(id)
    fun localBytes(c:Context)=speech?.let{LapkiLocalSpeechStore.localBytes(c,it)} ?: LapkiRnntStore.localBytes(c,id)
    fun localReady(c:Context)=speech?.let{LapkiLocalSpeechStore.ready(c,it)} ?: LapkiRnntStore.localReady(c,id)
}
private val packs=listOf(
    DictationPack(SharedGiga.Speech.GIGA4.id,"GigaAM v4 CTC",SharedGiga.Speech.GIGA4),
    DictationPack(LapkiRnntStore.BASE_ID,"GigaAM v4 RNNT"),
    DictationPack(LapkiRnntStore.DEV_ID,"GigaAM-Dev (IT)",patch=true),
    DictationPack(SharedGiga.Speech.GIGA3.id,"GigaAM v3",SharedGiga.Speech.GIGA3),
    DictationPack(SharedGiga.Speech.PUNCT.id,"GigaAM v3 · с пунктуацией",SharedGiga.Speech.PUNCT),
    DictationPack(SharedGiga.Speech.WHISPER.id,"Whisper Tiny",SharedGiga.Speech.WHISPER)
)
private val ctc=packs.first{it.id==SpeechModelsPolicy.CTC}
private val rnntPack=packs.first{it.id==SpeechModelsPolicy.RNNT}
private val itPatch=packs.first{it.id==SpeechModelsPolicy.IT}
private val older=packs.filter{it.speech!=null&&it.id!=SpeechModelsPolicy.CTC}
private fun description(p:DictationPack)=when(p.id){
    SpeechModelsPolicy.CTC->"Обычная диктовка · быстрая, русский и английский"
    SpeechModelsPolicy.RNNT->"Обычная диктовка · альтернативное распознавание, поддержка IT"
    SpeechModelsPolicy.IT->"Дополнение для технической диктовки"
    SharedGiga.Speech.GIGA3.id->"Обычная русская речь без пунктуации"
    SharedGiga.Speech.PUNCT.id->"Русская речь с пунктуацией"
    else->"Компактная модель для коротких фраз"
}
@Composable private fun ModelChoiceRow(title:String,summary:String,chosen:Boolean,enabled:Boolean,onClick:()->Unit){
    val amber=if(MaterialTheme.colorScheme.surface.luminance()<0.5f)Color(0xFFFFC36D) else Color(0xFF875100)
    Box(Modifier.fillMaxWidth().selectable(selected=chosen,enabled=enabled,role=Role.RadioButton,onClick=onClick)){
        SettingsInfoRow(title=title,summary=summary,trailing=if(chosen){{Text("✓ Выбрано",color=amber,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold)}}else null)
    }
}
private fun sizeMb(bytes:Long)=String.format(Locale.forLanguageTag("ru"),"%.1f МБ",bytes/1_000_000.0)
private data class ModelsSnapshot(val local:Set<String>,val bag:Set<String>,val sizes:Map<String,Long>,val busy:Boolean,val installed:Boolean) {
    fun available(id:String)=SpeechModelsPolicy.available(local,bag,id)
    fun route(id:String,preferLocal:Boolean)=when(SpeechModelsPolicy.route(id,preferLocal,local,bag)){
        SpeechModelsPolicy.Route.LOCAL->"Лапки"
        SpeechModelsPolicy.Route.BAG->"Мешочек"
        SpeechModelsPolicy.Route.LOCAL_BACKUP->"Лапки (резерв)"
        SpeechModelsPolicy.Route.BAG_BACKUP->"Мешочек (резерв)"
        else->"недоступна"
    }
}
private fun snapshot(c:Context):ModelsSnapshot {
    val installed=SharedGiga.providerInstalled(c)
    val shared=SharedGiga.ready(c).map{it.id}.toSet()+LapkiRnntStore.refreshShared(c,true)
    return ModelsSnapshot(packs.filter{it.localReady(c)}.map{it.id}.toSet(),shared,packs.associate{it.id to it.localBytes(c)},SharedGiga.busy(),installed)
}

@Composable internal fun LapkiSpeechModelsSettings(context:Context,bagAvailability:Boolean?,directTextStatus:String,downloadBag:()->Unit,wizardMode:Boolean=false) {
    val app=context.applicationContext
    val scope=rememberCoroutineScope()
    var state by remember{mutableStateOf(ModelsSnapshot(emptySet(),emptySet(),emptyMap(),false,bagAvailability==true))}
    var local by remember{mutableStateOf(SharedGiga.useLocalSpeech(app))}
    var selected by remember{mutableStateOf(SharedGiga.selected(app))}
    var rnnt by remember{mutableStateOf(LapkiRnntStore.normal(app))}
    var itMode by remember{mutableStateOf(LapkiRnntStore.it(app))}
    var msg by remember{mutableStateOf("")}
    var picker by remember{mutableStateOf<DictationPack?>(null)}
    var remove by remember{mutableStateOf<DictationPack?>(null)}
    var importPack by remember{mutableStateOf<DictationPack?>(null)}
    var active by remember{mutableStateOf<DictationPack?>(null)}
    var progress by remember{mutableIntStateOf(0)}
    var pendingDm by remember{mutableLongStateOf(LapkiSpeechDownload.active(app))}
    val background by SpeechDownloadWork.states.collectAsState()
    val permissionPrefs=remember{app.getSharedPreferences("lapki_speech_download_ui",0)}
    val notificationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
    fun promptForProgressNotification() {
        if(Build.VERSION.SDK_INT>=33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED &&
            !permissionPrefs.getBoolean("asked",false)) {
            permissionPrefs.edit().putBoolean("asked",true).apply()
            runCatching{notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)}
        }
    }
    var job by remember{mutableStateOf<Job?>(null)}
    var cancelling by remember{mutableStateOf(false)}
    var deleting by remember{mutableStateOf(false)}
    var installTask by remember{mutableStateOf<Job?>(null)}
    var sourcePicker by remember{mutableStateOf(false)}
    var storageDetails by remember{mutableStateOf(false)}
    var olderOpen by rememberSaveable{mutableStateOf(false)}
    var manageOpen by rememberSaveable{mutableStateOf(false)}
    var loaded by remember{mutableStateOf(false)}
    val operation=active!=null||background.active||pendingDm>=0||cancelling
    suspend fun refresh(){
        state=withContext(Dispatchers.IO){snapshot(app)}
        pendingDm=LapkiSpeechDownload.active(app)
        if(!background.active&&pendingDm<0) LapkiSpeechDownloadService.takeInterrupted(app)?.let{msg=it}
        val next=SpeechModelsPolicy.migrate(SharedGiga.selected(app),LapkiRnntStore.normal(app),SharedGiga.busy(),state.local,state.bag)
        if(!wizardMode && next.isNotEmpty()){
            if(next==SpeechModelsPolicy.RNNT)LapkiRnntStore.selectNormal(app,true)
            else SharedGiga.select(app,next)
        }
        local=SharedGiga.useLocalSpeech(app);selected=SharedGiga.selected(app)
        rnnt=LapkiRnntStore.normal(app);itMode=LapkiRnntStore.it(app);loaded=true
    }
    LaunchedEffect(Unit){while(isActive){refresh();delay(2500)}}
    fun choose(p:DictationPack){
        if(SharedGiga.busy()){msg="Сначала закончи диктовку.";return}
        if(!state.available(p.id)){msg="Сначала установи модель.";return}
        if(p.id==LapkiRnntStore.BASE_ID){
            if(!LapkiRnntStore.normal(app))LapkiRnntStore.selectNormal(app,true)
            rnnt=true;itMode=LapkiRnntStore.it(app)
        }else if(rnnt||selected!=p.id){
            LapkiRnntStore.selectNormal(app,false);SharedGiga.select(app,p.id)
            rnnt=false;itMode=false;selected=SharedGiga.selected(app)
        }
        msg=""
    }
    suspend fun installArchive(p:DictationPack,uri:Uri,replace:Boolean){
        val running=currentCoroutineContext();active=p;installTask=running[Job]
        try{
            withContext(Dispatchers.IO){LapkiLocalSpeechStore.install(app,requireNotNull(p.speech),uri,{!running.isActive},{v->scope.launch{progress=v}},replace)}
            msg="Модель проверена и установлена.";refresh()
        }catch(e:CancellationException){throw e}
        catch(e:Exception){msg=if(SharedGiga.busy())"Закончи диктовку и повтори установку." else "Не удалось установить модель. Проверь архив, свободное место и повтори."}
        finally{active=null;installTask=null}
    }
    val selectFile=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        val p=importPack;importPack=null
        if(uri!=null&&p!=null&&!operation){progress=0;msg="";job=scope.launch{installArchive(p,uri,p.id in state.local||p.localBytes(app)>0)}}
    }
    LaunchedEffect(background.token,background.outcome){
        if(background.outcome!=null){
            msg=background.outcome.orEmpty();refresh()
        }
    }
    fun download(p:DictationPack){
        if(operation)return
        if(p.patch&&!SpeechModelsPolicy.patchDownloadAllowed(state.local,state.bag)){
            msg="Сначала установите базу RNNT в Лапки или Мешочек.";return
        }
        if(SharedGiga.busy()){msg="Сначала завершите диктовку.";return}
        msg=""
        if(LapkiSpeechDownloadService.start(context,p.id,p.title,p.localBytes(app)>0))promptForProgressNotification()
        else msg="Не удалось запустить фоновую загрузку."
    }
    fun resumeSaved(){
        val id=LapkiSpeechDownload.active(app)
        if(id<0||background.active||active!=null)return
        val model=LapkiSpeechDownload.activeModel(app)
        val p=packs.firstOrNull{it.speech==model}?:return
        if(LapkiSpeechDownloadService.start(context,p.id,p.title,LapkiSpeechDownload.reinstall(app),id))
            promptForProgressNotification()
        else msg="Не удалось продолжить загрузку."
    }
    fun openBag(){
        val launch=context.packageManager.getLaunchIntentForPackage("ru.nanospora.evabag")
        if(launch==null){downloadBag();return}
        if(runCatching{context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}.isFailure)msg="Не удалось открыть Мешочек."
    }
    fun onModel(p:DictationPack){
        if(state.available(p.id))choose(p)
        else if(local)download(p)
        else openBag()
    }
    fun sourceChange(preferLocal:Boolean){
        if(SharedGiga.busy()||operation)return
        SharedGiga.useLocalSpeech(app,preferLocal);local=preferLocal;sourcePicker=false
    }
    val current=packs.firstOrNull{it.id==(if(rnnt)rnntPack.id else selected)}
    val baseAvailable=state.available(rnntPack.id)
    val patchAvailable=state.available(itPatch.id)
    val currentReady=current!=null&&state.available(current.id)
    val fallbackId=SpeechModelsPolicy.fallbackCtc(selected,local,state.local,state.bag)
    val fallback=packs.firstOrNull{it.id==fallbackId}
    val statusTitle=when{
        !loaded->"Проверяем модели диктовки…"
        currentReady||fallback!=null->"Диктовка готова"
        else->"Требуется скачать модель"
    }
    val statusSummary=when{
        !loaded->""
        rnnt&&baseAvailable&&itMode&&patchAvailable->"GigaAM-Dev (IT) · база: "+state.route(rnntPack.id,local)+" · патч: "+state.route(itPatch.id,local)
        rnnt&&baseAvailable&&itMode&&!patchAvailable->"GigaAM v4 RNNT · "+state.route(rnntPack.id,local)+" · IT-патч недоступен"
        currentReady&&current!=null->current.title+" · "+state.route(current.id,local)
        fallback!=null->"Выбранная модель недоступна. Резерв: "+fallback.title+" · "+state.route(fallback.id,local)
        else->if(wizardMode)"Рекомендуем GigaAM v4 RNNT + IT. Выберите и скачайте ниже." else "Рекомендуется GigaAM v4 CTC. Нажми на модель ниже."
    }
    SettingsCells(2,title="Модели диктовки"){i->
        if(i==0)SettingsInfoRow(title=statusTitle,summary=statusSummary)
        else SettingsLinkRow(title="Хранить модели в: "+if(local)"Лапках" else "Мешочке",
            summary="По умолчанию Мешочек, если доступен совместимый поставщик моделей, иначе Лапки. Ручной выбор сохраняется; файлы не переносятся.",enabled=!state.busy&&!operation,onClick={sourcePicker=true})
    }
    @Composable fun chooseRow(p:DictationPack){
        val chosen=if(p.id==rnntPack.id)rnnt else !rnnt&&selected==p.id
        val available=state.available(p.id)
        val detail=description(p)+(if(wizardMode)" · После установки "+sizeMb(p.bytes) else "")+if(available)" · "+state.route(p.id,local) else " · не установлена"
        if(available)ModelChoiceRow(title=p.title,summary=detail,chosen=chosen,enabled=!state.busy&&!operation,onClick={onModel(p)})
        else SettingsOperationButton(title=p.title,summary=detail,value=if(local)"Скачать · "+sizeMb(p.transfer) else "Скачать в Мешочке",enabled=loaded&&!operation&&!state.busy,onClick={onModel(p)})
    }
    if(!wizardMode)SettingsCells(1){chooseRow(ctc)}
    SettingsCells(3){i->when(i){
        0->chooseRow(rnntPack)
        1->SettingsSwitchRow(title="GigaAM-Dev (IT)",summary=when{
            !rnnt->"Включается при выборе RNNT"
            !baseAvailable||!patchAvailable->"Нужна база RNNT и IT-патч"
            else->"Только для технической речи · "+state.route(itPatch.id,local)
        },checked=rnnt&&itMode&&baseAvailable&&patchAvailable,
            enabled=rnnt&&baseAvailable&&patchAvailable&&!state.busy&&!operation,onCheckedChange={on->
                if(!SharedGiga.busy()){LapkiRnntStore.selectIt(app,on);itMode=on}
            })
        2->SettingsOperationButton(title=if(patchAvailable)"IT-патч · управлять" else if(wizardMode&&!local)"Открыть IT-патч в Мешочке" else "Скачать IT-патч в Лапки · "+sizeMb(itPatch.transfer),
            summary=when{
                !baseAvailable->"Сначала установи RNNT в Лапках или Мешочке"
                patchAvailable->state.route(itPatch.id,local)+" · "+sizeMb(itPatch.bytes)
                rnntPack.id in state.bag->"База уже в Мешочке. Повторно скачивать её не нужно."
                else->"Использует установленную базу RNNT"
            },enabled=baseAvailable&&!operation,onClick={if(patchAvailable)picker=itPatch else if(wizardMode&&!local)openBag() else download(itPatch)})
    }}
    if(wizardMode)SettingsCells(1){chooseRow(ctc)}
    SettingsCells(1+if(olderOpen)older.size else 0){i->
        if(i==0)SettingsLinkRow(title="Другие модели",value=if(olderOpen)"Свернуть" else "Развернуть",
            summary=older.firstOrNull{!rnnt&&selected==it.id}?.let{"Выбрана "+it.title} ?: "GigaAM v3, с пунктуацией и Whisper Tiny",
            onClick={olderOpen=!olderOpen})
        else chooseRow(older[i-1])
    }
    SettingsCells(1){SettingsLinkRow(title="Скачать и управлять моделями",value=if(manageOpen)"Свернуть" else "Развернуть",
        summary="Локальные копии, переустановка, импорт, удаление",onClick={manageOpen=!manageOpen})}
    @Composable fun managementRow(p:DictationPack){
        val bytes=state.sizes[p.id]?:0L
        val localStatus=when{
            p.id in state.local->"Лапки: "+sizeMb(bytes)
            bytes>0L->"Лапки: неполная · "+sizeMb(bytes)
            else->"Лапки: нет"
        }
        val bagStatus=if(p.id in state.bag)"Мешочек: готово" else "Мешочек: нет"
        SettingsOperationButton(title=if(bytes>0)"Управлять · "+p.title else "Скачать · "+p.title,
            summary=localStatus+" · "+bagStatus+if(bytes==0L)" · загрузка "+sizeMb(p.transfer) else "",
            enabled=!operation&&(!p.patch||bytes>0L||baseAvailable),onClick={if(bytes>0)picker=p else download(p)})
    }
    if(manageOpen){
        SettingsCells(2){i->if(i==0)managementRow(ctc) else SettingsOperationButton(title="Установить CTC из файла",enabled=!operation,onClick={importPack=ctc;runCatching{selectFile.launch(arrayOf("*/*"))}.onFailure{importPack=null;msg="Нет приложения для выбора файла."}})}
        SettingsCells(2){i->if(i==0)managementRow(rnntPack) else managementRow(itPatch)}
        for(p in older)SettingsCells(2){i->if(i==0)managementRow(p) else SettingsOperationButton(title="Установить из файла",enabled=!operation,onClick={importPack=p;runCatching{selectFile.launch(arrayOf("*/*"))}.onFailure{importPack=null;msg="Нет приложения для выбора файла."}})}
        SettingsCells(1){SettingsOperationButton(title=if(state.installed)"Открыть Мешочек" else "Скачать Мешочек",onClick=::openBag)}
    }
    if(background.active)SettingsCells(2){i->
        if(i==0)SettingsInfoRow(title=background.title+" · "+background.phase+
            (background.percent?.let{" "+it+"%"}.orEmpty()),
            summary=if(Build.VERSION.SDK_INT>=33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                "Загрузка идёт в фоне. Для отображения в шторке разрешите уведомления Лапок в системных настройках."
                else "Можно свернуть Лапки или погасить экран. Модель проверяется по SHA-256 перед установкой.")
        else SettingsOperationButton(title="Отменить",outlined=true,enabled=!background.cancelling,
            onClick={LapkiSpeechDownloadService.cancel(context,background.token)})
    }
    else if(pendingDm>=0 && active==null && !cancelling)SettingsCells(3){i->when(i){
        0->SettingsInfoRow(title="Сохранённая загрузка модели",summary="После перезапуска приложения системная загрузка могла продолжиться. Нажмите, чтобы возобновить проверку и установку.")
        1->SettingsOperationButton(title="Продолжить",onClick=::resumeSaved)
        else->SettingsOperationButton(title="Отменить сохранённую загрузку",outlined=true,onClick={
            cancelling=true;val id=pendingDm
            scope.launch{try{withContext(Dispatchers.IO){LapkiSpeechDownload.clear(app,id)};pendingDm=-1;msg="Загрузка отменена.";refresh()}finally{cancelling=false}}
        })
    }}
    else if(active!=null||cancelling)SettingsCells(if(deleting)1 else 2){i->
        if(i==0)SettingsInfoRow(title=if(deleting)"Удаление локальной модели…" else "Проверка и установка…",summary="Файлы проверяются по SHA-256 перед установкой.")
        else SettingsOperationButton(title="Отменить",outlined=true,enabled=!cancelling,onClick={
            cancelling=true;val running=job;val installing=installTask;running?.cancel();installing?.cancel()
            scope.launch{try{running?.join();installing?.join();msg="Операция отменена. Ранее установленные модели сохранены.";refresh()}finally{cancelling=false;active=null}}
        })
    }
    if(msg.isNotEmpty())SettingsCells(1){SettingsInfoRow(title=msg)}
    if(directTextStatus.isNotEmpty())SettingsCells(1){SettingsInfoRow(title="Стиль и перевод",summary=directTextStatus)}
    SettingsCells(1){SettingsLinkRow(title="Локальные модели · "+sizeMb(state.sizes.values.sum()),summary="Нажми для разбивки по моделям",onClick={storageDetails=true})}
    if(sourcePicker)AlertDialog(onDismissRequest={sourcePicker=false},title={Text("Хранить модели в")},text={
        Column{
            SettingsCells(2){i->if(i==0)ModelChoiceRow("Лапках","Локальные модели, без Мешочка",local,true){sourceChange(true)}
                else ModelChoiceRow("Мешочке",if(state.installed)"Общие модели" else "Мешочек не установлен",!local,true){sourceChange(false)}}
            SettingsOperationButton(title=if(state.installed)"Открыть Мешочек" else "Скачать Мешочек",onClick={sourcePicker=false;openBag()})
        }
    },confirmButton={TextButton(onClick={sourcePicker=false}){Text("Закрыть")}})
    if(storageDetails)AlertDialog(onDismissRequest={storageDetails=false},title={Text("Локальные модели · "+sizeMb(state.sizes.values.sum()))},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            SettingsCells(packs.size){i->val p=packs[i];val bytes=state.sizes[p.id]?:0L
                SettingsLinkRow(title=p.title,value=sizeMb(bytes),summary=if(p.id in state.local)"Установлена" else if(bytes>0L)"Неполная" else "Не установлена",
                    enabled=bytes>0L&&!operation,onClick={storageDetails=false;picker=p})
            }
        }
    },confirmButton={TextButton(onClick={storageDetails=false}){Text("Закрыть")}})

    picker?.let{p->
        val bytes=state.sizes[p.id]?:0L
        AlertDialog(onDismissRequest={picker=null},title={Text(p.title)},text={
            Column{
                SettingsInfoRow(title="Локально: "+sizeMb(bytes),summary="После установки: "+sizeMb(p.bytes))
                SettingsOperationButton(title=if(bytes>0)"Переустановить" else "Скачать в Лапки",summary=sizeMb(p.transfer),enabled=!operation,onClick={picker=null;download(p)})
                if(p.speech!=null)SettingsOperationButton(title="Установить из файла",enabled=!operation,onClick={picker=null;importPack=p;runCatching{selectFile.launch(arrayOf("*/*"))}.onFailure{importPack=null;msg="Нет приложения для выбора файла."}})
                if(bytes>0)SettingsOperationButton(title="Удалить из Лапок",outlined=true,enabled=!operation&&!state.busy,onClick={picker=null;remove=p})
                if(!local||p.id in state.bag)SettingsOperationButton(title="Открыть Мешочек",onClick={picker=null;openBag()})
            }
        },confirmButton={TextButton(onClick={picker=null}){Text("Закрыть")}})
    }
    remove?.let{p->
        AlertDialog(onDismissRequest={remove=null},title={Text("Удалить "+p.title+" из Лапок?")},
            text={Text("Освободится "+sizeMb(state.sizes[p.id]?:0L)+". Мешочек и его модели не затрагиваются."+if(p.id==LapkiRnntStore.BASE_ID)" IT-патч останется, но без доступной базы RNNT работать не сможет." else "")},
            dismissButton={TextButton(onClick={remove=null}){Text("Отмена")}},
            confirmButton={TextButton(onClick={
                remove=null
                if(operation||SharedGiga.busy()){msg="Сначала закончи диктовку или загрузку.";return@TextButton}
                active=p;progress=0;deleting=true
                job=scope.launch{try{
                    withContext(Dispatchers.IO){val speech=p.speech;if(speech!=null)LapkiLocalSpeechStore.delete(app,speech) else LapkiRnntStore.delete(app,p.id)}
                    refresh()
                    if(itMode&&(!state.available(LapkiRnntStore.BASE_ID)||!state.available(LapkiRnntStore.DEV_ID))){LapkiRnntStore.selectIt(app,false);itMode=false}
                    msg="Локальная копия удалена. Мешочек не изменён."
                }catch(e:Exception){msg="Удаление не завершено. Закончи диктовку и повтори."}finally{active=null;deleting=false}}
            }){Text("Удалить")}})
    }
}
