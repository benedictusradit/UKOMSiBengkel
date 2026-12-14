package com.example.sibengkel2.data

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentGatewayTest {
    @Test
    fun fakeGatewayKeepsPaymentStateInMemoryAndUsesThirtyMinuteDeadline() = runBlocking {
        val gateway = FakePaymentGateway()
        val before = System.currentTimeMillis()

        val created = gateway.createPayment(
            "BK-001",
            48_750L,
            2_500L,
            preferredChannel = PaymentChannel.QRIS
        )
        val repeated = gateway.createPayment("BK-001", 48_750L, 2_500L)
        val successful = gateway.simulateResult("BK-001", PaymentStatus.LUNAS, "QRIS")
        val fetched = gateway.getPaymentStatus("BK-001")

        assertEquals(PaymentStatus.MENUNGGU, created.status)
        assertEquals("QRIS", created.method)
        assertEquals(created.expiresAtMillis, repeated.expiresAtMillis)
        assertTrue(created.expiresAtMillis!! - before in (30 * 60 * 1000L - 1000L)..(30 * 60 * 1000L + 1000L))
        assertEquals(PaymentStatus.LUNAS, successful.status)
        assertEquals("QRIS", fetched.method)
        assertEquals(PaymentStatus.LUNAS, fetched.status)
    }

    @Test
    fun qrisResponseFromCoreApiIsMappedToInAppDetail() {
        val dto = Gson().fromJson(
            """
            {
              "booking_id": "42",
              "method": "QRIS",
              "status": "pending",
              "amount": 125000,
              "discount_amount": 25000,
              "expires_at": "2026-11-27T10:00:00+07:00",
              "redirect_url": null,
              "payment_detail": {
                "type": "qris",
                "acquirer": "gopay",
                "qr_image_url": "https://api.sandbox.midtrans.com/v2/qris/abc/qr-code",
                "qr_string": "00020101021226"
              }
            }
            """.trimIndent(),
            PaymentDto::class.java
        )

        val info = dto.toPaymentInfo()

        assertEquals(PaymentStatus.MENUNGGU, info.status)
        assertEquals("QRIS", info.method)
        assertNull(info.redirectUrl)
        assertTrue(info.detail?.isQris == true)
        assertEquals(
            "https://api.sandbox.midtrans.com/v2/qris/abc/qr-code",
            info.detail?.qrImageUrl
        )
    }

    @Test
    fun virtualAccountResponseFromCoreApiIsMappedToInAppDetail() {
        val dto = Gson().fromJson(
            """
            {
              "booking_id": "43",
              "method": "BCA_VA",
              "status": "pending",
              "amount": 125000,
              "discount_amount": 0,
              "expires_at": null,
              "redirect_url": null,
              "payment_detail": {
                "type": "va",
                "bank": "bca",
                "va_number": "812785002530231"
              }
            }
            """.trimIndent(),
            PaymentDto::class.java
        )

        val info = dto.toPaymentInfo()

        assertEquals("BCA Virtual Account", info.method)
        assertTrue(info.detail?.isVirtualAccount == true)
        assertEquals("812785002530231", info.detail?.vaNumber)
        assertEquals("bca", info.detail?.bank)
    }

    @Test
    fun snapResponseKeepsRedirectUrlWithoutInAppDetail() {
        val dto = Gson().fromJson(
            """
            {
              "booking_id": "44",
              "method": "GOPAY",
              "status": "pending",
              "amount": 125000,
              "discount_amount": 0,
              "expires_at": null,
              "redirect_url": "https://app.sandbox.midtrans.com/snap/v4/redirection/token",
              "payment_detail": null
            }
            """.trimIndent(),
            PaymentDto::class.java
        )

        val info = dto.toPaymentInfo()

        assertNull(info.detail)
        assertEquals("GoPay", info.method)
        assertEquals(
            "https://app.sandbox.midtrans.com/snap/v4/redirection/token",
            info.redirectUrl
        )
    }

    @Test
    fun danaAndOvoChannelsAreSeparateEwallets() {
        assertEquals("DANA", PaymentChannel.DANA.label)
        assertEquals("OVO", PaymentChannel.OVO.label)
        assertEquals(PaymentChannelGroup.E_WALLET, PaymentChannel.DANA.group)
        assertEquals(PaymentChannelGroup.E_WALLET, PaymentChannel.OVO.group)
    }

    @Test
    fun danaSnapResponseKeepsRedirectUrlForInAppCheckout() {
        val dto = Gson().fromJson(
            """
            {
              "booking_id": "46",
              "method": "DANA",
              "status": "pending",
              "amount": 125000,
              "discount_amount": 0,
              "expires_at": null,
              "redirect_url": "https://app.sandbox.midtrans.com/snap/v4/redirection/dana-token",
              "payment_detail": null
            }
            """.trimIndent(),
            PaymentDto::class.java
        )

        val info = dto.toPaymentInfo()

        assertEquals("DANA", info.method)
        assertNull(info.detail)
        assertEquals(
            "https://app.sandbox.midtrans.com/snap/v4/redirection/dana-token",
            info.redirectUrl
        )
    }

    @Test
    fun alfamartResponseFromCoreApiIsMappedToStorePaymentCode() {
        val dto = Gson().fromJson(
            """
            {
              "booking_id": "47",
              "method": "ALFAMART",
              "status": "pending",
              "amount": 125000,
              "discount_amount": 0,
              "expires_at": "2026-11-27T10:30:00+07:00",
              "redirect_url": null,
              "payment_detail": {
                "type": "cstore",
                "store": "alfamart",
                "payment_code": "1234567890123456"
              }
            }
            """.trimIndent(),
            PaymentDto::class.java
        )

        val info = dto.toPaymentInfo()

        assertEquals("Alfamart", info.method)
        assertTrue(info.detail?.isCstore == true)
        assertTrue(info.detail?.isInApp == true)
        assertEquals("alfamart", info.detail?.store)
        assertEquals("1234567890123456", info.detail?.paymentCode)
    }

    @Test
    fun shopeepayResponseFromCoreApiIsMappedToInAppDeeplink() {
        val dto = Gson().fromJson(
            """
            {
              "booking_id": "48",
              "method": "SHOPEEPAY",
              "status": "pending",
              "amount": 125000,
              "discount_amount": 0,
              "expires_at": "2026-11-27T10:30:00+07:00",
              "redirect_url": null,
              "payment_detail": {
                "type": "shopeepay",
                "deeplink": "https://simulator.sandbox.midtrans.com/shopeepay/deeplink/abc"
              }
            }
            """.trimIndent(),
            PaymentDto::class.java
        )

        val info = dto.toPaymentInfo()

        assertEquals("ShopeePay", info.method)
        assertTrue(info.detail?.isShopeePay == true)
        assertTrue(info.detail?.isInApp == true)
        assertEquals(
            "https://simulator.sandbox.midtrans.com/shopeepay/deeplink/abc",
            info.detail?.deeplink
        )
        assertEquals(PaymentChannelGroup.E_WALLET, PaymentChannel.SHOPEEPAY.group)
    }

    @Test
    fun geraiOptionsAreAddedWithoutRemovingTheExistingChannels() {
        assertEquals("Alfamart", PaymentChannel.ALFAMART.label)
        assertEquals("Indomaret", PaymentChannel.INDOMARET.label)
        assertEquals(PaymentChannelGroup.STORE, PaymentChannel.ALFAMART.group)
        assertEquals(PaymentChannelGroup.STORE, PaymentChannel.INDOMARET.group)
        assertEquals(
            listOf(
                "QRIS", "BCA_VA", "MANDIRI_VA", "BRI_VA", "BNI_VA", "PERMATA_VA",
                "GOPAY", "OVO", "DANA", "SHOPEEPAY", "CARD", "ALFAMART", "INDOMARET"
            ),
            PaymentChannelConfig.activeChannels.map { it.name }
        )
    }
}
