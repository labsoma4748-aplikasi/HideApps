package id.hideapps

import android.content.Context
import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.*

/**
 * Jam Wis (Istiwa') dan tanggal Hijriah.
 *
 * Jam Istiwa': pukul 12:00 = saat zawal (matahari tepat di atas meridian) di lokasi pondok.
 *   istiwa = UTC + bujur/15 jam + perata waktu (equation of time).
 * Tanggal Hijriah berganti saat maghrib (terbenam matahari), bukan tengah malam.
 */
object Waktu {
    // Koordinat Pondok Pesantren Sidogiri, Pasuruan
    const val BUJUR = 112.87
    const val LINTANG = -7.64

    private const val KEY_ADJ = "hijri_adj"
    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

    private val BULAN = arrayOf(
        "Muharram", "Shafar", "Rabi'ul Awal", "Rabi'ul Akhir", "Jumadil Ula", "Jumadil Akhirah",
        "Rajab", "Sya'ban", "Ramadhan", "Syawal", "Dzulqa'dah", "Dzulhijjah"
    )
    private val HARI = arrayOf("Ahad", "Senin", "Selasa", "Rabu", "Kamis", "Jum'at", "Sabtu")

    /** Perata waktu (menit) dan deklinasi matahari (radian). */
    private fun matahari(utcMillis: Long): Pair<Double, Double> {
        val n = utcMillis / 86_400_000.0 + 2440587.5 - 2451545.0
        val l = Math.toRadians((280.460 + 0.9856474 * n).mod(360.0))
        val g = Math.toRadians((357.528 + 0.9856003 * n).mod(360.0))
        val lam = l + Math.toRadians(1.915) * sin(g) + Math.toRadians(0.020) * sin(2 * g)
        val eps = Math.toRadians(23.439 - 0.0000004 * n)
        val ra = atan2(cos(eps) * sin(lam), cos(lam))
        val dek = asin(sin(eps) * sin(lam))
        val e = (Math.toDegrees(l - ra) + 180).mod(360.0) - 180
        return e * 4 to dek
    }

    /** Waktu Istiwa' dalam milidetik (dibaca sebagai jam UTC). */
    fun istiwa(now: Long = System.currentTimeMillis()): Long {
        val (eot, _) = matahari(now)
        return now + ((BUJUR * 4 + eot) * 60_000).toLong()
    }

    /** Jam terbenam matahari dalam waktu Istiwa' (± 18:xx). */
    private fun maghribJam(now: Long): Double {
        val (_, dek) = matahari(now)
        val phi = Math.toRadians(LINTANG)
        val cosH = (sin(Math.toRadians(-0.833)) - sin(phi) * sin(dek)) / (cos(phi) * cos(dek))
        return 12 + Math.toDegrees(acos(cosH.coerceIn(-1.0, 1.0))) / 15
    }

    /** Jam Wis format 12 jam, mis. "4:00". */
    fun jam(now: Long = System.currentTimeMillis()): String {
        val c = Calendar.getInstance(UTC).apply { timeInMillis = istiwa(now) }
        val h = c.get(Calendar.HOUR_OF_DAY) % 12
        return "%d:%02d".format(if (h == 0) 12 else h, c.get(Calendar.MINUTE))
    }

    fun detik(now: Long = System.currentTimeMillis()): Int =
        Calendar.getInstance(UTC).apply { timeInMillis = istiwa(now) }.get(Calendar.SECOND)

    /** Milidetik sampai detik Istiwa' berikutnya. */
    fun sampaiDetikBerikut(now: Long = System.currentTimeMillis()): Long =
        1_000 - istiwa(now).mod(1_000L) + 15

    // ---------- Koreksi Hijriah (−2..+2 hari, menyesuaikan rukyah/ketetapan setempat) ----------
    fun koreksi(ctx: Context) =
        ctx.getSharedPreferences("hider", Context.MODE_PRIVATE).getInt(KEY_ADJ, 0)

    fun setKoreksi(ctx: Context, v: Int) =
        ctx.getSharedPreferences("hider", Context.MODE_PRIVATE).edit().putInt(KEY_ADJ, v).apply()

    /** Contoh: "Selasa, 27 Jumadil Akhirah 1448 H" (setelah maghrib sudah hari berikutnya). */
    fun hijriah(ctx: Context, now: Long = System.currentTimeMillis()): String {
        val ist = istiwa(now)
        val jamSekarang = (ist / 3_600_000.0).mod(24.0)
        var hariTambah = koreksi(ctx)
        val malam = jamSekarang >= maghribJam(now)
        if (malam) hariTambah += 1

        val ic = IslamicCalendar(android.icu.util.TimeZone.getTimeZone("UTC"), ULocale("id_ID"))
        ic.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        ic.timeInMillis = ist + hariTambah * 86_400_000L

        // Nama hari tidak ikut koreksi tanggal
        val hariCal = Calendar.getInstance(UTC).apply {
            timeInMillis = ist + (if (malam) 86_400_000L else 0L)
        }
        val hari = HARI[hariCal.get(Calendar.DAY_OF_WEEK) - 1]
        val tgl = ic.get(android.icu.util.Calendar.DAY_OF_MONTH)
        val bln = BULAN[ic.get(android.icu.util.Calendar.MONTH).coerceIn(0, 11)]
        val thn = ic.get(android.icu.util.Calendar.YEAR)
        return (if (malam) "Malam " else "") + "$hari, $tgl $bln $thn H"
    }
}
