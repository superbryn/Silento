package com.example.silento

import android.Manifest
import android.app.NotificationManager
import android.content.*
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.telephony.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat

// Data structure for the "Big Four" cellular stats
data class TowerInfo(
    val mcc: String = "---",
    val mnc: String = "---",
    val lac: String = "---",
    val cid: String = "---"
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Request Location Permissions (Crucial for Cell ID)
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
        setContent { SilentoApp() }
    }

    @Composable
    fun SilentoApp() {
        val context = this
        val clipboard = LocalClipboardManager.current
        val sharedPref = remember { context.getSharedPreferences("SilentoPrefs", Context.MODE_PRIVATE) }

        var currentTower by remember { mutableStateOf(TowerInfo()) }
        var savedCid by remember { mutableStateOf(sharedPref.getString("LOCK_ID", "NONE") ?: "NONE") }

        Column(
            modifier = Modifier.fillMaxSize().background(Color(0xFF0D0D0D)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Silento", fontSize = 52.sp, fontWeight = FontWeight.Black, color = Color(0xFFD0BCFF), fontFamily = FontFamily.Cursive)
            Text("CELLULAR ANALYTICS", fontSize = 10.sp, color = Color.Gray, letterSpacing = 2.sp)

            Spacer(modifier = Modifier.height(40.dp))

            // --- NETWORK DASHBOARD ---
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(8.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("LIVE HARDWARE FEED", color = Color(0xFF03DAC5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(20.dp))

                    Row(Modifier.fillMaxWidth()) {
                        StatItem("MCC (Country)", currentTower.mcc, Modifier.weight(1f)) { clipboard.setText(AnnotatedString(currentTower.mcc)) }
                        StatItem("MNC (Carrier)", currentTower.mnc, Modifier.weight(1f)) { clipboard.setText(AnnotatedString(currentTower.mnc)) }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth()) {
                        StatItem("LAC / TAC", currentTower.lac, Modifier.weight(1f)) { clipboard.setText(AnnotatedString(currentTower.lac)) }
                        StatItem("CELL ID", currentTower.cid, Modifier.weight(1f)) { clipboard.setText(AnnotatedString(currentTower.cid)) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
            Text("ACTIVE LOCK: $savedCid", color = if (savedCid == "NONE") Color.Gray else Color(0xFFBB86FC), fontWeight = FontWeight.Bold)

            Spacer(modifier = Modifier.weight(1f))

            // MAIN BUTTON: SCAN & LOCK
            Button(
                onClick = {
                    val info = getLiveTowerData(context)
                    if (info.cid != "---") {
                        currentTower = info
                        savedCid = info.cid
                        sharedPref.edit().putString("LOCK_ID", info.cid).apply()
                        applySilentMode(context)
                    } else {
                        Toast.makeText(context, "Scan Failed. Check Signal/GPS.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
            ) {
                Text("SCAN & LOCK LOCATION", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // RESET BUTTON: CLEAR ALL
            TextButton(
                onClick = {
                    savedCid = "NONE"
                    currentTower = TowerInfo()
                    sharedPref.edit().remove("LOCK_ID").apply()

                    val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    Toast.makeText(context, "Lock Cleared & Volume Restored", Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("RESET CONFIGURATION", color = Color(0xFFCF6679))
            }
        }
    }

    @Composable
    fun StatItem(label: String, value: String, modifier: Modifier, onCopy: () -> Unit) {
        Column(modifier = modifier.clickable { onCopy(); }.padding(4.dp)) {
            Text(label, fontSize = 11.sp, color = Color.Gray)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (value != "---") Icon(Icons.Default.ContentCopy, "", tint = Color(0xFF03DAC5), modifier = Modifier.size(14.dp).padding(start = 6.dp))
            }
        }
    }

    private fun getLiveTowerData(context: Context): TowerInfo {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return TowerInfo()

        val allInfo = tm.allCellInfo ?: return TowerInfo()
        for (info in allInfo) {
            if (info.isRegistered) {
                return when (info) {
                    is CellInfoLte -> TowerInfo(info.cellIdentity.mccString ?: "---", info.cellIdentity.mncString ?: "---", info.cellIdentity.tac.toString(), info.cellIdentity.ci.toString())
                    is CellInfoNr -> { // 5G Support
                        val id = info.cellIdentity as CellIdentityNr
                        TowerInfo(id.mccString ?: "---", id.mncString ?: "---", id.tac.toString(), (id.nci % 1000000).toString())
                    }
                    is CellInfoGsm -> TowerInfo(info.cellIdentity.mccString ?: "---", info.cellIdentity.mncString ?: "---", info.cellIdentity.lac.toString(), info.cellIdentity.cid.toString())
                    else -> TowerInfo()
                }
            }
        }
        return TowerInfo()
    }

    private fun applySilentMode(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        } else {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
            Toast.makeText(context, "Target Captured. Silencing...", Toast.LENGTH_SHORT).show()
        }
    }
}