package com.example.sibengkel2.data

import com.example.sibengkel2.BuildConfig
import com.example.sibengkel2.R
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.concurrent.ConcurrentHashMap

enum class PaymentChannel(
    val label: String,
    val description: String,
    val group: PaymentChannelGroup,
    val iconRes: Int,
    val badge: String? = null
) {
    QRIS(
        "QRIS",
        "Scan via GoPay, OVO, DANA, atau m-Banking.",
        PaymentChannelGroup.INSTANT,
        R.drawable.ic_payment_qr,
        "Instan"
    ),
    BCA_VA(
        "BCA Virtual Account",
        "Bayar melalui Virtual Account BCA.",
        PaymentChannelGroup.BANK,
        R.drawable.ic_payment_bank
    ),
    MANDIRI_VA(
        "Mandiri Virtual Account",
        "Bayar melalui Virtual Account Mandiri.",
        PaymentChannelGroup.BANK,
        R.drawable.ic_payment_bank
    ),
    BRI_VA(
        "BRI Virtual Account",
        "Bayar melalui Virtual Account BRI.",
        PaymentChannelGroup.BANK,
        R.drawable.ic_payment_bank
    ),
    BNI_VA(
        "BNI Virtual Account",
        "Bayar melalui Virtual Account BNI.",
        PaymentChannelGroup.BANK,
        R.drawable.ic_payment_bank
    ),
    PERMATA_VA(
        "Permata Virtual Account",
        "Bayar melalui Virtual Account Permata.",
        PaymentChannelGroup.BANK,
        R.drawable.ic_payment_bank
    ),
    GOPAY(
        "GoPay",
        "Pembayaran melalui aplikasi GoPay.",
        PaymentChannelGroup.E_WALLET,
        R.drawable.ic_payment_wallet
    ),
    OVO(
        "OVO",
        "Lanjutkan pembayaran di aplikasi OVO.",
        PaymentChannelGroup.E_WALLET,
        R.drawable.ic_payment_phone
    ),
    DANA(
        "DANA",
        "Lanjutkan pembayaran di aplikasi DANA.",
        PaymentChannelGroup.E_WALLET,
        R.drawable.ic_payment_phone
    ),
    SHOPEEPAY(
        "ShopeePay",
        "Lanjutkan pembayaran di aplikasi ShopeePay.",
        PaymentChannelGroup.E_WALLET,
        R.drawable.ic_payment_wallet
    ),
    ALFAMART(
        "Alfamart",
        "Bayar tunai di kasir Alfamart.",
        PaymentChannelGroup.STORE,
        R.drawable.ic_payment_store
    ),
    INDOMARET(
        "Indomaret",
        "Bayar tunai di kasir Indomaret.",
        PaymentChannelGroup.STORE,
        R.drawable.ic_payment_store
    ),
    CARD(
        "Visa / Mastercard / JCB",
        "Dilindungi 3D Secure.",
        PaymentChannelGroup.CARD,
        R.drawable.ic_payment_card
    )
}

enum class PaymentChannelGroup(val label: String, val trailingLabel: String? = null) {
    INSTANT("Pembayaran Instan"),
    BANK("Transfer Bank (Virtual Account)", "Cek otomatis"),
    E_WALLET("E-Wallet"),
    CARD("Kartu Debit / Kredit"),
    STORE("Bayar di Gerai (Alfamart / Indomaret)")
}

object PaymentChannelConfig {
    val activeChannels: List<PaymentChannel> = listOf(
        PaymentChannel.QRIS,
        PaymentChannel.BCA_VA,
        PaymentChannel.MANDIRI_VA,
        PaymentChannel.BRI_VA,
        PaymentChannel.BNI_VA,
        PaymentChannel.PERMATA_VA,
        PaymentChannel.GOPAY,
        PaymentChannel.OVO,
        PaymentChannel.DANA,
        PaymentChannel.SHOPEEPAY,
        PaymentChannel.CARD,
        PaymentChannel.ALFAMART,
        PaymentChannel.INDOMARET
    )
}

enum class PaymentStatus(val label: String) {
    BELUM_BAYAR("Belum Bayar"),
    MENUNGGU("Menunggu Pembayaran"),
    LUNAS("Lunas"),
    GAGAL("Gagal"),
    KEDALUWARSA("Kedaluwarsa"),
    PERLU_DIKEMBALIKAN("Perlu Dikembalikan"),
    DIKEMBALIKAN("Dikembalikan")
}

data class PaymentInfo(
    val bookingId: String,
    val method: String,
    val status: PaymentStatus,
    val amount: Long,
    val expiresAtMillis: Long?,
    val redirectUrl: String? = null,
    val discountAmount: Long = 0L,
    val detail: PaymentDetail? = null
)

/** Instruksi bayar dari Midtrans Core API yang bisa dirender langsung di aplikasi. */
data class PaymentDetail(
    val type: String,
    val bank: String? = null,
    val acquirer: String? = null,
    val qrString: String? = null,
    val qrImageUrl: String? = null,
    val vaNumber: String? = null,
    val billKey: String? = null,
    val billerCode: String? = null,
    val store: String? = null,
    val paymentCode: String? = null,
    val deeplink: String? = null,
) {
    val isQris: Boolean get() = type == "qris"
    val isVirtualAccount: Boolean get() = type == "va"
    val isMandiriBill: Boolean get() = type == "echannel"
    val isCstore: Boolean get() = type == "cstore"
    val isShopeePay: Boolean get() = type == "shopeepay"

    val isInApp: Boolean
        get() = isQris || isVirtualAccount || isMandiriBill || isCstore || isShopeePay
}

interface PaymentGateway {
    suspend fun getPaymentOptions(bookingId: String): List<String>
    suspend fun createPayment(
        bookingId: String,
        amount: Long,
        discountAmount: Long = 0L,
        preferredChannel: PaymentChannel? = null
    ): PaymentInfo
    suspend fun getPaymentStatus(bookingId: String): PaymentInfo
    suspend fun retryPayment(bookingId: String): PaymentInfo
    suspend fun simulateResult(
        bookingId: String,
        status: PaymentStatus,
        method: String
    ): PaymentInfo
}

class FakePaymentGateway : PaymentGateway {
    private val payments = ConcurrentHashMap<String, PaymentInfo>()

    override suspend fun getPaymentOptions(bookingId: String): List<String> =
        listOf("Transfer Bank", "E-Wallet", "QRIS")

    override suspend fun createPayment(
        bookingId: String,
        amount: Long,
        discountAmount: Long,
        preferredChannel: PaymentChannel?
    ): PaymentInfo {
        require(bookingId.isNotBlank()) { "Kode booking tidak tersedia." }
        require(amount >= 0L) { "Jumlah pembayaran tidak valid." }
        val existing = payments[bookingId]
        if (existing != null) return existing
        return PaymentInfo(
            bookingId = bookingId,
            method = preferredChannel?.label ?: "Pilih cara bayar",
            status = PaymentStatus.MENUNGGU,
            amount = amount,
            expiresAtMillis = System.currentTimeMillis() + PAYMENT_TIMEOUT_MILLIS,
            discountAmount = discountAmount
        ).also { payments[bookingId] = it }
    }

    override suspend fun getPaymentStatus(bookingId: String): PaymentInfo {
        val payment = payments[bookingId]
            ?: throw IllegalStateException("Data simulasi pembayaran tidak ditemukan.")
        if (payment.status == PaymentStatus.MENUNGGU &&
            (payment.expiresAtMillis ?: Long.MAX_VALUE) <= System.currentTimeMillis()
        ) {
            return payment.copy(status = PaymentStatus.KEDALUWARSA)
                .also { payments[bookingId] = it }
        }
        return payment
    }

    override suspend fun retryPayment(bookingId: String): PaymentInfo {
        val previous = getPaymentStatus(bookingId)
        return previous.copy(
            method = "Pilih cara bayar",
            status = PaymentStatus.MENUNGGU,
            expiresAtMillis = System.currentTimeMillis() + PAYMENT_TIMEOUT_MILLIS
        ).also { payments[bookingId] = it }
    }

    override suspend fun simulateResult(
        bookingId: String,
        status: PaymentStatus,
        method: String
    ): PaymentInfo {
        require(status in setOf(PaymentStatus.LUNAS, PaymentStatus.GAGAL, PaymentStatus.MENUNGGU)) {
            "Status simulasi tidak didukung."
        }
        val previous = getPaymentStatus(bookingId)
        if (previous.status != PaymentStatus.MENUNGGU) {
            throw IllegalStateException("Waktu pembayaran telah habis.")
        }
        return previous.copy(status = status, method = method).also { payments[bookingId] = it }
    }

    private companion object {
        const val PAYMENT_TIMEOUT_MILLIS = 30 * 60 * 1000L
    }
}

class ApiPaymentGateway : PaymentGateway {
    override suspend fun getPaymentOptions(bookingId: String): List<String> =
        ApiRepository.getPaymentOptions().unwrap()

    override suspend fun createPayment(
        bookingId: String,
        amount: Long,
        discountAmount: Long,
        preferredChannel: PaymentChannel?
    ): PaymentInfo {
        val channel = preferredChannel
            ?: throw IllegalArgumentException("Pilih saluran pembayaran terlebih dahulu.")
        return ApiRepository.createPayment(bookingId, channel.name).unwrap().toPaymentInfo()
    }

    override suspend fun getPaymentStatus(bookingId: String): PaymentInfo =
        ApiRepository.getPaymentStatus(bookingId).unwrap().toPaymentInfo()

    override suspend fun retryPayment(bookingId: String): PaymentInfo =
        ApiRepository.retryPayment(bookingId).unwrap().toPaymentInfo()

    override suspend fun simulateResult(
        bookingId: String,
        status: PaymentStatus,
        method: String
    ): PaymentInfo = throw IllegalStateException("Simulasi pembayaran tidak aktif.")

    private fun <T> ApiResult<T>.unwrap(): T = when (this) {
        is ApiResult.Success -> value
        is ApiResult.Error -> throw IllegalStateException(error.message)
        is ApiResult.NetworkError -> throw IllegalStateException(message)
    }
}

/** Memetakan respons pembayaran server, termasuk detail Core API, ke model UI. */
internal fun PaymentDto.toPaymentInfo(): PaymentInfo = PaymentInfo(
    bookingId = bookingId,
    method = PaymentChannel.values().firstOrNull { it.name == method }?.label ?: method,
    status = when (status) {
        "paid" -> PaymentStatus.LUNAS
        "failed" -> PaymentStatus.GAGAL
        "expired" -> PaymentStatus.KEDALUWARSA
        "refund_required" -> PaymentStatus.PERLU_DIKEMBALIKAN
        "refunded" -> PaymentStatus.DIKEMBALIKAN
        "pending" -> PaymentStatus.MENUNGGU
        else -> throw IllegalStateException("Status pembayaran dari server tidak dikenal.")
    },
    amount = amount,
    expiresAtMillis = expiresAt?.let { value ->
        try {
            OffsetDateTime.parse(value).toInstant().toEpochMilli()
        } catch (error: DateTimeParseException) {
            throw IllegalStateException("Waktu kedaluwarsa pembayaran tidak valid.", error)
        }
    },
    redirectUrl = redirectUrl,
    discountAmount = discountAmount,
    detail = paymentDetail?.let { detail ->
        PaymentDetail(
            type = detail.type.orEmpty(),
            bank = detail.bank,
            acquirer = detail.acquirer,
            qrString = detail.qrString,
            qrImageUrl = detail.qrImageUrl,
            vaNumber = detail.vaNumber,
            billKey = detail.billKey,
            billerCode = detail.billerCode,
            store = detail.store,
            paymentCode = detail.paymentCode,
            deeplink = detail.deeplink
        )
    }
)

object PaymentGateways {
    val current: PaymentGateway by lazy {
        if (BuildConfig.PAYMENT_SIMULATION) FakePaymentGateway() else ApiPaymentGateway()
    }
}
