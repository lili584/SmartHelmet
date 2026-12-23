@file:Suppress("DEPRECATION","MissingPermission")
package cn.ride.helmet.data

import cn.ride.helmet.domain.Assembler
import android.app.Activity
import android.bluetooth.*
import android.bluetooth.le.*
import android.os.*
import java.util.UUID

class Radio(val host: Activity, val onChange: (String)->Unit, val receive: (String,Long)->Unit) {
    private fun id(n:Int) = UUID.fromString("9b6e000$n-13c9-4d1a-9b0b-63f3bdf42180")
    private val cccd = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private val adapter get() = host.getSystemService(BluetoothManager::class.java).adapter
    private val handler = Handler(Looper.getMainLooper())
    private val assembler = Assembler()
    private var scan:ScanCallback? = null
    private var link:BluetoothGatt? = null
    private var rx:BluetoothGattCharacteristic? = null
    var writing = false
        private set
    private var writeId=0L
    private val early=ArrayDeque<Pair<String,Long>>()
    val devices = linkedMapOf<String,BluetoothDevice>()
    var ready = false
        private set
    private fun stopScan() {
        val callback = scan
        scan = null
        if(callback!=null) runCatching { adapter.bluetoothLeScanner?.stopScan(callback) }
    }
    fun close(msg:String) {
        stopScan()
        devices.clear()
        val g = link
        link = null
        ready = false
        rx = null
        writing = false
        assembler.clear();early.clear()
        runCatching { g?.close() }
        onChange(msg)
    }
    fun checkBluetooth() {
        if ((scan!=null || link!=null) && !runCatching { adapter?.isEnabled==true }.getOrDefault(false))
            close("蓝牙已关闭或权限已撤销")
    }
    fun search() {
        close("搜索中…")
        runCatching {
            if(adapter==null || !host.packageManager.hasSystemFeature("android.hardware.bluetooth_le")) return close("设备不支持低功耗蓝牙")
            val scanner = adapter.bluetoothLeScanner ?: return close("请打开蓝牙")
            val cb = object:ScanCallback() {
                override fun onScanFailed(code:Int) { if(scan===this) close("搜索失败 $code") }
                override fun onScanResult(type:Int,r:ScanResult) {
                    if(scan!==this) return
                    val name = r.scanRecord?.deviceName.orEmpty()
                    if(!name.startsWith("SmartHelmet") && r.scanRecord?.serviceUuids?.any { it.uuid==id(1) }!=true) return
                    if(devices.put(r.device.address,r.device)==null) onChange("发现头盔，请选择")
                }
            }
            scan = cb
            scanner.startScan(cb)
            handler.postDelayed({
                if(scan===cb) {
                    stopScan()
                    onChange(if(devices.isEmpty()) "未找到头盔" else "请选择头盔")
                }
            },10000)
        }.onFailure { close("请检查蓝牙和权限") }
    }
    fun connect(d:BluetoothDevice) {
        close("连接中…")
        val g = runCatching { d.connectGatt(host,false,callback,BluetoothDevice.TRANSPORT_LE) }.getOrNull()
            ?: return close("连接失败")
        link = g
        handler.postDelayed({ if(link===g && !ready) close("连接或订阅超时") },12000)
    }
    fun send(cmd:String):Boolean {
        val c = rx ?: return false
        if(!ready || writing || cmd.length>20) return false
        c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        c.value = cmd.toByteArray(Charsets.US_ASCII)
        writing = runCatching { link?.writeCharacteristic(c)==true }.getOrDefault(false)
        val id=++writeId
        if(writing) handler.postDelayed({ if(id==writeId && writing) close("写入超时，请重连") },2500)
        return writing
    }
    private fun dispatch(g:BluetoothGatt, f:()->Unit) {
        handler.post { if(link===g) runCatching(f).onFailure { close("连接异常") } }
    }
    private val callback = object:BluetoothGattCallback() {
        override fun onConnectionStateChange(g:BluetoothGatt,s:Int,state:Int) = dispatch(g) {
            if(s!=0 || state!=BluetoothProfile.STATE_CONNECTED || !g.discoverServices()) close("已断开")
            else onChange("正在订阅")
        }
        override fun onServicesDiscovered(g:BluetoothGatt,s:Int) = dispatch(g) {
            val service = g.getService(id(1))
            val tx = service?.getCharacteristic(id(2))
            val r = service?.getCharacteristic(id(3))
            val desc = tx?.getDescriptor(cccd)
            if(s!=0 || tx==null || r==null || desc==null || tx.properties and 16==0 ||
                r.properties and 8==0 || !g.setCharacteristicNotification(tx,true)) {
                close("头盔服务不匹配")
            } else {
                rx = r
                desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                if(!g.writeDescriptor(desc)) close("订阅失败")
            }
        }
        override fun onDescriptorWrite(g:BluetoothGatt,d:BluetoothGattDescriptor,s:Int) = dispatch(g) {
            if(s!=0) close("订阅失败") else {
                ready=true
                onChange("已订阅")
                while(early.isNotEmpty()) {
                    val (line,t)=early.removeFirst()
                    if(SystemClock.elapsedRealtime()-t<=3000) receive(line,t)
                }
            }
        }
        override fun onCharacteristicChanged(g:BluetoothGatt,c:BluetoothGattCharacteristic) {
            val bytes = c.value?.clone() ?: return
            val t = SystemClock.elapsedRealtime()
            dispatch(g) { if(c.uuid==id(2)) assembler.accept(bytes,t)?.let { if(ready) receive(it,t) else { if(early.size>=8) early.removeFirst();early.addLast(it to t) } } }
        }
        override fun onCharacteristicWrite(g:BluetoothGatt,c:BluetoothGattCharacteristic,s:Int) = dispatch(g) {
            writing=false
            if(s!=0) close("写入异常，结果未知，请重连") else receive("write_complete",SystemClock.elapsedRealtime())
        }
    }
}

