// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Future
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Explicit signature-scoped local extension. No SDK, HTTP, or implicit alternate provider. */
internal object EvaTranslatorBridge {
    
    private val pin=TranslatorBridgePolicy.CERT_SHA256.chunked(2).map{it.toInt(16).toByte()}.toByteArray()
    private val main=Handler(Looper.getMainLooper())
    private fun lane(name:String)=ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,ArrayBlockingQueue<Runnable>(1),
        { task->Thread(task,name).apply{isDaemon=true}},ThreadPoolExecutor.AbortPolicy())
    private val statusLane=lane("EvaTranslatorStatus")
    private val manageLane=lane("EvaTranslatorManage")
    private val translateLane=lane("EvaTranslatorText")
    data class Reply(val bundle:Bundle?=null,val error:String?=null,val ipcMs:Long=-1)
    data class Timing(val ipcMs:Long,val serviceMs:Long?,val inferenceMs:Long?,val cold:Boolean?)
    data class Status(val installed:Boolean?=null,val trusted:Boolean=false,val checked:Boolean=false,
        val readyRu:Boolean=false,val readyEn:Boolean=false,val state:String="idle",val bytes:Long=-1,
        val total:Long=-1,val message:String?=null,val wifiOnly:Boolean?=null,val version:String?=null,
        val error:String?=null,val unsupported:Boolean=false) {
        val ready get()=checked&&TranslatorBridgePolicy.ready(true,TranslatorBridgePolicy.PROTOCOL,readyRu,readyEn,state)
        val busy get()=checked&&TranslatorBridgePolicy.busy(state)
    }
    data class TranslationReply(val text:String?=null,val error:String?=null,val timing:Timing?=null)
    private fun trust(context:Context,provider:TranslatorBridgePolicy.Provider):String?=try {
        val pm=context.packageManager
        val info=pm.resolveContentProvider(provider.authority,0)
        if(info==null) {
            val installed=runCatching{pm.getPackageInfo(provider.pkg,0)}.isSuccess
            if(installed)"provider_missing" else "missing_provider"
        } else {
            val perm=runCatching{pm.getPermissionInfo(provider.permission,0)}.getOrNull()
            val granted=perm!=null&&perm.packageName==provider.pkg&&
                (perm.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE)==PermissionInfo.PROTECTION_SIGNATURE&&
                context.checkSelfPermission(provider.permission)==PackageManager.PERMISSION_GRANTED
            val same=pm.checkSignatures(context.packageName,provider.pkg)==PackageManager.SIGNATURE_MATCH
            val pinned=pm.hasSigningCertificate(provider.pkg,pin,PackageManager.CERT_INPUT_SHA256)&&
                pm.hasSigningCertificate(context.packageName,pin,PackageManager.CERT_INPUT_SHA256)
            if(TranslatorBridgePolicy.trusted(provider,info.packageName,info.authority,info.exported,same,pinned,granted))null else "untrusted_provider"
        }
    }catch(_:RuntimeException){"untrusted_provider"}
    private fun call(context:Context,provider:TranslatorBridgePolicy.Provider, method:String, extras:Bundle?=null, stop:AtomicBoolean?=null):Reply {
        if(stop?.get()==true||LapkiTranslation.provider(context)!=provider||LapkiTranslation.engine(context)!=TranslationEnginePolicy.EXTERNAL)return Reply(error="cancelled")
        trust(context,provider)?.let{return Reply(error=it)}
        return try {
            val client=context.contentResolver.acquireUnstableContentProviderClient(Uri.parse("content://"+provider.authority))?:return Reply(error="missing_provider")
            client.use {
                trust(context,provider)?.let{return Reply(error=it)}
                if(stop?.get()==true||LapkiTranslation.provider(context)!=provider||LapkiTranslation.engine(context)!=TranslationEnginePolicy.EXTERNAL)return Reply(error="cancelled")
                val start=SystemClock.elapsedRealtime()
                val result=it.call(method,null,extras)
                Reply(bundle=result,error=if(result==null)"no_response" else null,ipcMs=SystemClock.elapsedRealtime()-start)
            }
        }catch(_:SecurityException){Reply(error="untrusted_provider")}
        catch(_:Exception){Reply(error="ipc_failure")}
    }
    private fun Bundle.bool(key:String):Boolean?=get(key) as? Boolean
    private fun Bundle.number(key:String):Long?=get(key) as? Long
    private fun Bundle.code(key:String):Int?=get(key) as? Int
    private fun Bundle.string(key:String,max:Int):String?=(get(key) as? String)?.takeIf{it.length<=max}
    private fun code(reply:Reply):String=reply.error?:runCatching{reply.bundle?.string("error",160)}.getOrNull()?:"provider_error"
    private fun capabilities(context:Context,provider:TranslatorBridgePolicy.Provider):Pair<Bundle?,String?> {
        val reply=call(context,provider,"capabilities")
        val b=reply.bundle ?:return null to code(reply)
        return try {
            if(b.bool("ok")!=true||b.code("protocol")!=TranslatorBridgePolicy.PROTOCOL||
                b.bool("ready_ru")==null||b.bool("ready_en")==null||b.string("version",100).isNullOrBlank())
                null to "protocol_mismatch" else b to null
        }catch(_:RuntimeException){null to "protocol_mismatch"}
    }
    fun readStatus(context:Context,provider:TranslatorBridgePolicy.Provider):Status {
        val (cap,err)=capabilities(context,provider)
        if(cap==null)return Status(installed=err!="missing_provider",trusted=err!="missing_provider"&&err!="provider_missing"&&err!="untrusted_provider",error=err)
        val version=cap.string("version",100)
        val reply=call(context,provider,"status")
        val b=reply.bundle?:return Status(true,true,version=version,error=code(reply),unsupported=true)
        return try {
            val state=b.string("state",32);val bytes=b.number("bytes");val total=b.number("total")?.let{TranslatorBridgePolicy.normalizeTotal(it)}
            val ru=b.bool("ready_ru");val en=b.bool("ready_en");val wifi=b.bool("wifi_only")
            val protocol=b.code("protocol")
            if(b.bool("ok")!=true||protocol==null||bytes==null||total==null||ru==null||en==null||wifi==null||
                !TranslatorBridgePolicy.validStatus(protocol,state,bytes,total))
                Status(true,true,version=version,error=code(reply),unsupported=true)
            else Status(true,true,true,ru,en,state!!,bytes,total,b.string("message",1024),wifi,version,
                error=if(state=="error")b.string("error",160)?:"provider_error" else null)
        }catch(_:RuntimeException){Status(true,true,version=version,error="protocol_mismatch",unsupported=true)}
    }
    fun translatePart(context:Context,provider:TranslatorBridgePolicy.Provider,text:String,source:String,target:String,stop:AtomicBoolean):TranslationReply {
        if(!TranslatorBridgePolicy.validRequest(text,source,target))return TranslationReply(error="invalid_request")
        val reply=call(context,provider,"translate",Bundle().apply{putString("text",text);putString("source",source);putString("target",target)},stop)
        val b=reply.bundle?:return TranslationReply(error=code(reply))
        return try {
            if(b.containsKey("protocol")&&b.code("protocol")!=TranslatorBridgePolicy.PROTOCOL)
                return TranslationReply(error="protocol_mismatch")
            if(b.bool("ok")!=true)return TranslationReply(error=code(reply))
            val value=b.string("text",TranslatorBridgePolicy.MAX_OUTPUT)
            if(!TranslatorBridgePolicy.validOutput(value))return TranslationReply(error="invalid_response")
            val service=b.number("service_ms")?.takeIf{it>=0L&&it<=reply.ipcMs}
            val inference=b.number("inference_ms")?.takeIf{it>=0L&&it<=reply.ipcMs&&(service==null||it<=service)}
            TranslationReply(value,timing=Timing(reply.ipcMs,service,inference,b.bool("cold")))
        }catch(_:RuntimeException){TranslationReply(error="invalid_response")}
    }
    fun change(context:Context,provider:TranslatorBridgePolicy.Provider,method:String,wifi:Boolean,confirmed:Boolean,stop:AtomicBoolean):Reply {
        if(stop.get())return Reply(error="cancelled")
        if(method !in setOf("download","cancel","delete"))return Reply(error="invalid_request")
        if(method=="delete"&&!confirmed)return Reply(error="confirmation_required")
        val (cap,err)=capabilities(context,provider)
        if(cap==null)return Reply(error=err)
        val extras=Bundle().apply{if(method=="download")putBoolean("wifi_only",wifi);if(method=="delete")putBoolean("confirmed",confirmed)}
        val reply=call(context,provider,method,extras,stop)
        val b=reply.bundle?:return reply
        return try {
            if(b.bool("ok")==true&&b.bool("accepted")==true)Reply(bundle=b,ipcMs=reply.ipcMs)
            else Reply(error=b.string("error",160)?:"not_accepted",ipcMs=reply.ipcMs)
        }catch(_:RuntimeException){Reply(error="protocol_mismatch")}
    }
    fun installed(context:Context,provider:TranslatorBridgePolicy.Provider):Boolean=
        runCatching{context.packageManager.getPackageInfo(provider.pkg,0)}.isSuccess
    fun openComponent(context:Context,provider:TranslatorBridgePolicy.Provider):Boolean {
        if(trust(context,provider)!=null)return false
        val intent=context.packageManager.getLaunchIntentForPackage(provider.pkg)?:return false
        if(intent.component?.packageName!=provider.pkg)return false
        return runCatching{context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true}.getOrDefault(false)
    }
    private fun <T> submit(pool:ThreadPoolExecutor,timeoutMs:Long,failure:(String)->T,
        work:(AtomicBoolean)->T,done:(T)->Unit):()->Unit {
        val settled=AtomicBoolean(false);val stopped=AtomicBoolean(false)
        var future:Future<*>?=null
        val timeout=Runnable {
            if(settled.compareAndSet(false,true)) {
                stopped.set(true);future?.cancel(true);done(failure("timeout"))
            }
        }
        try {
            future=pool.submit{
                val result=try {work(stopped)}catch(_:Exception){failure("ipc_failure")}
                main.post {
                    if(settled.compareAndSet(false,true)){main.removeCallbacks(timeout);done(result)}
                }
            }
            main.postDelayed(timeout,timeoutMs)
        }catch(_:RuntimeException){
            main.post{if(settled.compareAndSet(false,true))done(failure("local_busy"))}
        }
        return {
            stopped.set(true)
            if(settled.compareAndSet(false,true)){main.removeCallbacks(timeout);future?.cancel(true)}
        }
    }
    fun statusAsync(context:Context,provider:TranslatorBridgePolicy.Provider,done:(Status)->Unit):()->Unit =
        submit(statusLane,8_000L,{error->Status(error=error)},{readStatus(context.applicationContext,provider)},done)
    fun manageAsync(context:Context,provider:TranslatorBridgePolicy.Provider,method:String,wifi:Boolean,confirmed:Boolean,done:(Reply)->Unit):()->Unit =
        submit(manageLane,10_000L,{error->Reply(error=error)},{stop->change(context.applicationContext,provider,method,wifi,confirmed,stop)},done)
    fun <T> translateAsync(failure:(String)->T, work:(AtomicBoolean)->T,done:(T)->Unit):()->Unit =
        submit(translateLane,120_000L,failure,work,done)
    fun ui(action:()->Unit){main.post(action)}
}
