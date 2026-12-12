package app.runscope.mobile.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.util.Base64
import android.util.AtomicFile
import kotlinx.coroutines.*
import java.io.File
import java.net.*
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal const val CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
internal fun cleanCode(text: String) = text.uppercase(Locale.ROOT).filterNot { it.isWhitespace() || it=='-' }
private const val PORT = 38443
private val magic = "RunScope2\u0000".toByteArray()

internal fun privateIp(text: String): Inet4Address? {
    val values = text.split('.').map { it.toIntOrNull() ?: return null }
    if (values.size!=4 || values.joinToString(".")!=text || values.any { it !in 0..255 }) return null
    if (!(values[0]==10 || values[0]==172 && values[1] in 16..31 || values[0]==192 && values[1]==168)) return null
    return InetAddress.getByAddress(ByteArray(4){ values[it].toByte() }) as Inet4Address
}

internal fun sameLan(a: Inet4Address, b: Inet4Address, prefix: Int): Boolean {
    fun bits(ip: Inet4Address) = java.nio.ByteBuffer.wrap(ip.address).int
    val minPrefix = when (a.address[0].toInt() and 255) { 10 -> 8; 172 -> 12; else -> 16 }
    if (prefix !in minPrefix..30 || a==b) return false
    val mask = -1 shl (32-prefix)
    val host = bits(b) and mask.inv()
    return (bits(a) and mask)==(bits(b) and mask) && host!=0 && host!=mask.inv()
}

private data class Lan(val network: Network, val ip: Inet4Address, val prefix: Int) {
    fun contains(other: Inet4Address) = sameLan(ip,other,prefix)
}

@Suppress("DEPRECATION")
private fun Context.wifiLan(): Lan {
    val cm = getSystemService(ConnectivityManager::class.java)
    for (net in cm.allNetworks) {
        val caps = cm.getNetworkCapabilities(net) ?: continue
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) continue
        for (link in cm.getLinkProperties(net)?.linkAddresses.orEmpty()) {
            val ip = privateIp(link.address.hostAddress ?: continue) ?: continue
            return Lan(net, ip, link.prefixLength)
        }
    }
    throw PairError("휴대폰을 PC와 같은 Wi-Fi에 연결해 주세요.")
}

internal class PairError(val explanation: String) : Exception(explanation)
internal class WifiProof(val certificate: ByteArray, val token: String)

internal fun verifyPc(packet: ByteArray, code: String): WifiProof? {
    if (packet.size !in 400..1400 || !packet.copyOf(magic.size).contentEquals(magic)) return null
    if (code.length!=12 || !code.all { it in CODE_ALPHABET }) return null
    val der = packet.copyOfRange(magic.size+32,packet.size)
    val salt = MessageDigest.getInstance("SHA-256").digest(der)
    val spec = PBEKeySpec(code.toCharArray(),salt,100000,256)
    val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    spec.clearPassword()
    val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key,"HmacSHA256")) }
    if (!MessageDigest.isEqual(mac.doFinal("pc".toByteArray()),packet.copyOfRange(magic.size,magic.size+32))) return null
    val id = UUID.randomUUID().toString().replace("-","")
    val proof = mac.doFinal("phone:$id".toByteArray()).joinToString("") { "%02x".format(Locale.ROOT,it) }
    return WifiProof(der,"$id.$proof")
}

internal class WifiPair(private val context: Context) {
    private val stored = AtomicFile(File(context.noBackupFilesDir,"wifi-session"))
    @Synchronized fun forget() = stored.delete()
    @Synchronized fun address(): String? = runCatching { stored.openRead().bufferedReader().use { it.readLine() } }.getOrNull()
    @Synchronized fun connect(): ServerHttp {
        val lines = stored.openRead().bufferedReader().use { it.readLines() }
        val peer = requireNotNull(privateIp(lines[0]))
        val lan = context.wifiLan()
        if (!lan.contains(peer)) throw PairError("PC와 같은 Wi-Fi에 연결해 주세요.")
        return ServerHttp(PcSession(Base64.decode(lines[2],Base64.NO_WRAP),lines[1]),lines[0],lan.network)
    }
    @Synchronized private fun save(host: String, proof: WifiProof) {
        val out = stored.startWrite()
        try {
            val cert = Base64.encodeToString(proof.certificate,Base64.NO_WRAP)
            out.write(("$host\n"+proof.token+"\n"+cert).toByteArray())
            stored.finishWrite(out)
        } catch (e: Exception) { stored.failWrite(out); throw e }
    }

    suspend fun pair(input: String, manual: String): String = withContext(Dispatchers.IO) {
        val code = cleanCode(input)
        if (code.length!=12 || !code.all { it in CODE_ALPHABET }) throw PairError("PC에 표시된 12자 코드를 확인해 주세요.")
        val lan = context.wifiLan()
        val peer = if (manual.isBlank()) null else privateIp(manual.trim())?.takeIf(lan::contains)
            ?: throw PairError("같은 Wi-Fi에 연결된 PC의 사설 IPv4 주소를 입력해 주세요.")
        val lock = context.applicationContext.getSystemService(WifiManager::class.java)
            .createMulticastLock("RunScope-discovery")
        lock.acquire()
        try {
            DatagramSocket(null).use { socket ->
                socket.reuseAddress = true
                lan.network.bindSocket(socket)
                socket.bind(InetSocketAddress(if (peer==null) PORT else 0))
                socket.soTimeout = 350
                val until = android.os.SystemClock.elapsedRealtime()+5500
                val seen = mutableSetOf<Int>()
                while (android.os.SystemClock.elapsedRealtime()<until) {
                    ensureActive()
                    if (peer!=null) {
                        val request = magic.copyOf(1100)
                        socket.send(DatagramPacket(request,request.size,peer,PORT))
                    }
                    val packet = DatagramPacket(ByteArray(1450),1450)
                    try { socket.receive(packet) } catch (_: SocketTimeoutException) { continue }
                    val ip = packet.address as? Inet4Address ?: continue
                    if (packet.port!=PORT || !lan.contains(ip) || (peer!=null && ip!=peer)) continue
                    val bytes = packet.data.copyOf(packet.length)
                    if (!bytes.copyOf(magic.size).contentEquals(magic) || !seen.add(bytes.contentHashCode())) continue
                    if (seen.size>8) break
                    val proof = verifyPc(bytes,code) ?: continue
                    ensureActive()
                    val host = requireNotNull(ip.hostAddress)
                    val http = ServerHttp(PcSession(proof.certificate,proof.token),host,lan.network)
                    // Persist after verifying the PC proof so a lost first HTTPS reply is retryable.
                    save(host,proof)
                    http.verify()
                    return@withContext host
                }
                throw PairError(if (seen.isNotEmpty()) "코드가 맞지 않아요. PC에 표시된 코드를 확인해 주세요."
                    else "PC를 찾지 못했어요. 실행기와 Wi-Fi를 확인하거나 PC 주소를 입력해 주세요.")
            }
        } finally { lock.release() }
    }
}
