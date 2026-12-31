// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.TextImprovementResult
import ru.govorun.keyboard.TextImprovementStatus
import java.util.concurrent.atomic.AtomicBoolean

/** Generic local translator extension. Qwen stays optional; never implicit fallback. */
internal object LapkiTranslation {
    private const val ENGINE="lapki_translation_engine"
    private const val WIFI="lapki_translation_wifi"
    private const val SPLIT="lapki_translation_split_long_text"
    const val ATTRIBUTION="Powered by Google Translate"
    data class State(val status:EvaTranslatorBridge.Status=EvaTranslatorBridge.Status(),
        val refreshing:Boolean=false,val mutation:Boolean=false,val notice:String?=null) {
        val ready get()=status.ready&&!mutation
        val busy get()=status.busy||mutation
    }
    private class Slot {
        val mutable=MutableStateFlow(State())
        var refreshInFlight=false
        var actionInFlight=false
        var revision=0L
        var pendingUntil=0L
        var pendingKind:String?=null
        val refreshWaiters=mutableListOf<()->Unit>()
    }
    private const val PROVIDER="lapki_translation_provider"
    private val slots=TranslatorBridgePolicy.Provider.values().associateWith{Slot()}
    fun provider(context:Context)=TranslatorBridgePolicy.provider(Appearance.prefs(context).getString(PROVIDER,null))
    fun selectProvider(context:Context,value:TranslatorBridgePolicy.Provider) {
        Appearance.prefs(context).edit().putString(PROVIDER,value.id).apply()
        refresh(context)
    }
    fun states(value:TranslatorBridgePolicy.Provider)=slots.getValue(value).mutable.asStateFlow()
    fun providerLabel(context:Context)=provider(context).label
    fun engine(context:Context)=TranslationEnginePolicy.engine(Appearance.prefs(context).getString(ENGINE,TranslationEnginePolicy.QWEN))
    fun select(context:Context,value:String){Appearance.prefs(context).edit().putString(ENGINE,TranslationEnginePolicy.engine(value)).apply()}
    // The standalone component preserves the TEST14 preference; a new/unset component allows mobile data.
    private fun wifiKey(value:TranslatorBridgePolicy.Provider)=if(value==TranslatorBridgePolicy.Provider.TRANSLATOR)WIFI else WIFI+"_bag"
    fun wifi(context:Context,chosen:TranslatorBridgePolicy.Provider=provider(context))=
        Appearance.prefs(context).getBoolean(wifiKey(chosen),false)
    fun wifi(context:Context,value:Boolean,chosen:TranslatorBridgePolicy.Provider=provider(context)){
        Appearance.prefs(context).edit().putBoolean(wifiKey(chosen),value).apply()
    }
    fun splitLongText(context:Context)=Appearance.prefs(context).getBoolean(SPLIT,true)
    fun splitLongText(context:Context,value:Boolean){Appearance.prefs(context).edit().putBoolean(SPLIT,value).apply()}
    fun external(context:Context,style:String?)=TranslationEnginePolicy.external(engine(context),style)
    fun ready(context:Context)=slots.getValue(provider(context)).mutable.value.ready
    fun unavailableHint(context:Context)="Установите компонент «"+providerLabel(context)+"» и русский пакет: Модели и диктовка → Переводчик."
    fun describe(error:String?):String=when(error) {
        "missing_provider"->"Выбранный компонент не установлен."
        "provider_missing"->"Установлена версия без поддержки этого переводчика. Обновите приложение."
        "untrusted_provider"->"Подпись, разрешение или поставщик Переводчика не совпадают. Используйте официальные APK Евы."
        "protocol_mismatch","unsupported","no_response"->"Поставщик не подтвердил совместимый протокол или состояние. Откройте его отдельное окно."
        "cancel_unsupported"->"Переводчик не может безопасно отменить этот запрос. Загрузка не объявлена отменённой."
        "timeout"->"Переводчик не ответил вовремя. Исходный текст сохранён; состояние операции уточните."
        "local_busy"->"Предыдущая операция ещё не завершилась. Подождите и проверьте снова."
        else->if(error.isNullOrBlank())"Нет подтверждённого результата." else "Переводчик: "+error.take(160)
    }
    fun refresh(context:Context,done:()->Unit={}) {
        val chosen=provider(context); val slot=slots.getValue(chosen)
        refreshSlot(context,chosen,slot,done)
    }
    private fun refreshSlot(context:Context,chosen:TranslatorBridgePolicy.Provider,slot:Slot,done:()->Unit={}) {
        if(provider(context)!=chosen){done();return}
        if(slot.actionInFlight){done();return}
        if(slot.refreshWaiters.size<64)slot.refreshWaiters.add(done) else done()
        if(slot.refreshInFlight)return
        slot.refreshInFlight=true
        val stamp=slot.revision
        slot.mutable.value=slot.mutable.value.copy(refreshing=true)
        EvaTranslatorBridge.statusAsync(context.applicationContext,chosen){status->
            slot.refreshInFlight=false
            val now=SystemClock.elapsedRealtime()
            if(stamp==slot.revision) {
                val old=slot.mutable.value
                val observed=status.checked&&TranslatorBridgePolicy.operationObserved(slot.pendingKind,status.state,status.ready)
                val expired=slot.pendingKind!=null&&slot.pendingUntil<=now
                val changed=status.checked&&old.status.checked&&
                    (status.state!=old.status.state||status.ready!=old.status.ready)
                if(observed||expired){slot.pendingKind=null;slot.pendingUntil=0L}
                slot.mutable.value=old.copy(status=status,refreshing=false,
                    mutation=slot.actionInFlight||slot.pendingUntil>now,
                    notice=if(observed||expired||changed) null else old.notice)
            } else slot.mutable.value=slot.mutable.value.copy(refreshing=false)
            val callbacks=slot.refreshWaiters.toList();slot.refreshWaiters.clear();callbacks.forEach{it()}
            if(stamp!=slot.revision&&!slot.actionInFlight&&provider(context)==chosen)refreshSlot(context,chosen,slot)
        }
    }
    fun check(context:Context,reply:(Boolean)->Unit):()->Unit {
        val canceled=AtomicBoolean(false);val chosen=provider(context)
        refresh(context){if(!canceled.get())reply(provider(context)==chosen&&ready(context))}
        return {canceled.set(true)}
    }
    private fun mutate(context:Context,method:String,confirmed:Boolean=false) {
        val chosen=provider(context);val slot=slots.getValue(chosen)
        val old=slot.mutable.value;val s=old.status
        if(slot.actionInFlight||slot.mutable.value.mutation||!s.trusted||!s.checked)return
        val allowed=when(method){
            "download"->TranslatorBridgePolicy.downloadable(s.checked,s.ready,s.state,slot.actionInFlight)
            "cancel"->TranslatorBridgePolicy.cancellable(s.checked,s.ready,s.state,slot.actionInFlight)
            "delete"->TranslatorBridgePolicy.deletable(s.checked,s.ready,s.state,slot.actionInFlight,confirmed)
            else->false
        }
        if(!allowed)return
        // Explicit tap is queued by the bounded manage lane even when a status poll is in flight.
        // Provider checks the real state; the revision fences any older poll.
        slot.actionInFlight=true
        slot.revision++
        slot.mutable.value=old.copy(mutation=true,notice="Ожидаем подтверждение Переводчика…")
        EvaTranslatorBridge.manageAsync(context.applicationContext,chosen,method,wifi(context,chosen),confirmed){reply->
            slot.actionInFlight=false
            slot.revision++
            slot.pendingKind=if(reply.error==null||reply.error=="timeout")method else null
            slot.pendingUntil=if(slot.pendingKind!=null)SystemClock.elapsedRealtime()+2000 else 0
            val notice=if(reply.error==null)"Запрос принят. Проверяем состояние; завершение подтвердит Переводчик."
                else describe(reply.error)
            // Never mark a package deleted, installed or cancelled from an accepted request alone.
            slot.mutable.value=slot.mutable.value.copy(mutation=slot.pendingUntil>SystemClock.elapsedRealtime(),notice=notice,status=slot.mutable.value.status.copy(checked=false))
            if(provider(context)==chosen)refreshSlot(context,chosen,slot)
        }
    }
    fun download(context:Context)=mutate(context,"download")
    fun cancelDownload(context:Context)=mutate(context,"cancel")
    fun delete(context:Context,confirmed:Boolean)=mutate(context,"delete",confirmed)
    fun openComponent(context:Context)=EvaTranslatorBridge.openComponent(context,provider(context))

    private data class Result(val result:TextImprovementResult,val metrics:List<EvaTranslatorBridge.Timing> = emptyList())
    fun translate(context:Context,text:String,style:String,progress:(Int,Int)->Unit,
        splitOverride:Boolean?=null,timing:((EvaTranslatorBridge.Timing)->Unit)?=null,
        completed:(TextImprovementResult)->Unit):()->Unit {
        val chosen=provider(context)
        val split=splitOverride?:splitLongText(context)
        val parts=MlKitTranslationPlan.plan(text,split)
        if(parts==null){
            completed(TextImprovementResult(if(split||text.length>LlmEditChunks.MAX_TOTAL)TextImprovementStatus.TOO_LONG else TextImprovementStatus.FAILED));return {}
        }
        val total=parts.count{it.process()}
        if(total==0){completed(TextImprovementResult(TextImprovementStatus.UNCHANGED,text));return {}}
        val app=context.applicationContext
        val source=if(style=="EN_TO_RU")"en" else "ru"
        val target=if(style=="EN_TO_RU")"ru" else "en"
        if(!TranslationEnginePolicy.translates(style)){completed(TextImprovementResult(TextImprovementStatus.FAILED));return {}}
        fun failed(error:String?=null)=Result(TextImprovementResult(TextImprovementStatus.FAILED,previewNotice=
            if(!split)"Цельный перевод не выполнен. Исходный текст сохранён. "+describe(error) else describe(error)))
        return EvaTranslatorBridge.translateAsync(::failed,{stop->
            if(provider(app)!=chosen)return@translateAsync failed("cancelled")
            val status=EvaTranslatorBridge.readStatus(app,chosen)
            if(!status.ready)return@translateAsync Result(TextImprovementResult(TextImprovementStatus.UNAVAILABLE))
            val assembly=LlmEditChunks.Assembly(text,parts)
            val metrics=ArrayList<EvaTranslatorBridge.Timing>()
            var calls=0
            for(part in parts){
                if(stop.get()||provider(app)!=chosen)return@translateAsync failed("cancelled")
                if(!part.process()){assembly.append(part,null);continue}
                val index=++calls
                EvaTranslatorBridge.ui{if(!stop.get())progress(index,total)}
                val translated=EvaTranslatorBridge.translatePart(app,chosen,part.core(),source,target,stop)
                val value=translated.text?:return@translateAsync failed(translated.error)
                if(stop.get()||provider(app)!=chosen)return@translateAsync failed("cancelled")
                val checked=MlKitTranslationPlan.validate(part.core(),value,style,split)?:return@translateAsync failed("validation_failed")
                assembly.append(part,checked);translated.timing?.let{metrics.add(it)}
            }
            val result=assembly.finish()
            if(result.text()==text)Result(TextImprovementResult(TextImprovementStatus.UNCHANGED,text),metrics)
            else Result(TextImprovementResult(TextImprovementStatus.OK,result.text(),needsPreview=true,
                previewNotice=ATTRIBUTION+if(result.protectedParts()>0)"\nЗащищённые фрагменты оставлены без изменений: "+result.protectedParts()+"." else ""),metrics)
        }){result->
            if(provider(app)!=chosen){completed(failed("cancelled").result)}else{
                result.metrics.forEach{timing?.invoke(it)}
                completed(result.result)
            }
        }
    }
}
