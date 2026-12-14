package com.alesssz.cuaderno.online

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/**
 * User-started transfer of execution results. No runtime creation, no execute
 * requests, no wake locks, no restart after process death and no boot receiver.
 */
internal class TransferService:Service(){
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        val manager=requireNotNull(getSystemService(NotificationManager::class.java))
        manager.createNotificationChannel(NotificationChannel("colab_transfer","Resultados de Colab",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notice=Notification.Builder(this,"colab_transfer")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Cuaderno · Colab")
            .setContentText("Recibiendo resultados de una ejecución remota")
            .setContentIntent(open).setOngoing(true).build()
        try{
            startForeground(2201,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }catch(e:Exception){stopSelf()}
        return START_NOT_STICKY
    }
    override fun onTimeout(startId:Int,fgsType:Int){stopSelf(startId)}
}
