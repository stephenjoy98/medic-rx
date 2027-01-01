package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.Code
import io.github.stephenjoy98.medicrx.scan.Codes
import io.github.stephenjoy98.medicrx.scan.Gs1
import io.github.stephenjoy98.medicrx.scan.Symbology.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Reading barcodes, and never taking a private one for a product. */
class CodesTest {
    private val gs = "\u001D"

    @Test fun pepcid() = assertEquals(Code.Product("062600388926"), Codes.read(UPC_A, "062600388926"))

    @Test fun sameProductHoweverItIsWritten() {
        assertEquals(Code.Product("062600388926"), Codes.read(EAN_13, "0062600388926"))
        assertEquals(Code.Product("062600388926"), Codes.read(DATA_MATRIX, "0100062600388926"))
    }

    @Test fun damagedIsReadAgain() {
        assertNull(Codes.read(UPC_A, "062600388927"))
        assertNull(Codes.read(EAN_13, "12345"))
    }

    @Test fun upcE() {
        assertEquals("042100005264", Codes.expandUpcE("04252614"))
        assertEquals("012345000058", Codes.expandUpcE("01234558"))
        assertNull(Codes.expandUpcE("91234558"))
    }

    @Test fun gs1WithEverything() {
        val code = Codes.read(DATA_MATRIX, "${gs}01000626003889261728090010AB12$gs" + "21SERIAL9")
        assertEquals(Code.Product("062600388926", LocalDate.of(2028, 9, 30), "AB12"), code)
    }

    @Test fun dayZeroIsTheLastDay() {
        assertEquals(LocalDate.of(2028, 2, 29), Gs1.date("280200"))
        assertEquals(LocalDate.of(2027, 2, 28), Gs1.date("270200"))
        assertEquals(LocalDate.of(2027, 2, 5), Gs1.date("270205"))
        assertNull(Gs1.date("271300"))
        assertNull(Gs1.date("270230"))
    }

    @Test fun printedForm() = assertEquals(
        Gs1("00062600388926", LocalDate.of(2028, 9, 30), "AB12"), Gs1.parse("(01)00062600388926(17)280900(10)AB12"),
    )

    @Test fun pharmacyLabelsArePrivate() {
        for (raw in listOf("RX1234567", "1234567", "0012345678901", "7654321-02", "https://pharmacy.example/r/1", "01", "", "010006260038892", "0112345678901234"))
            assertEquals(raw, Code.Private, Codes.read(CODE_128, raw))
        assertEquals(Code.Private, Codes.read(DATA_MATRIX, "10LOTONLY"))
    }

    @Test fun shopsOwnLabelsArePrivate() {
        assertEquals(Code.Private, Codes.read(UPC_A, "412345678903"))
        assertEquals(Code.Private, Codes.read(UPC_A, "212345678909".let(::withCheck)))
        assertEquals(Code.Private, Codes.read(EAN_13, "2012345678900".let(::withCheck)))
        // Inside a GS1 code too.
        assertEquals(Code.Private, Codes.read(CODE_128, "01" + withCheck("00212345678900")))
    }

    @Test fun qrCodesOfProducts() {
        val all = Code.Product("062600388926", LocalDate.of(2028, 9, 30), "AB12")
        assertEquals(all, Codes.read(QR, "https://id.gs1.org/01/00062600388926/10/AB12?17=280930"))
        assertEquals(all, Codes.read(QR, "https://example.com/shop/01/062600388926/10/AB12?utm=x&17=280900#top"))
        assertEquals(Code.Product("062600388926", null, "A/1"), Codes.read(QR, "https://id.gs1.org/01/00062600388926/10/A%2F1"))
    }

    @Test fun otherQrCodesArePrivate() {
        for (raw in listOf("https://pharmacy.example/refill/1234567", "https://example.com/01/", "https://example.com/01/00062600388927", "RX1234567", "WIFI:S:home;;",
            "https://example.com/?01=00062600388926")) assertEquals(raw, Code.Private, Codes.read(QR, raw))
    }

    /** [s] with its last digit put right. */
    private fun withCheck(s: String) = ('0'..'9').map { s.dropLast(1) + it }.first(Codes::checkDigitOk)

    /** As on a sensor's or pump's box, with made-up numbers: when it was made is never the expiry date. */
    @Test fun medicalDevice() {
        val sensor = Codes.read(DATA_MATRIX, "0100099999123463" + "11260501" + "17271031" + "104471200016" + gs + "21900112233445" + gs + "241AB-CD-007" + gs + "301")
        assertEquals(Code.Product("099999123463", LocalDate.of(2027, 10, 31), "4471200016", LocalDate.of(2026, 5, 1), 1), sensor)
        // The box of ten and one out of it, whose fields come in another order.
        val box = Codes.read(DATA_MATRIX, "0120399999000127" + "11260628" + "17280628" + "10AB1C06282600") as Code.Product
        val one = Codes.read(DATA_MATRIX, "0110399999000120" + "10AB1C06282600" + gs + "11260628" + "17280628") as Code.Product
        assertEquals(LocalDate.of(2028, 6, 28), one.expiry)
        assertEquals(box.lot, one.lot)
        assertTrue(Codes.sameItem(box.gtin, one.gtin))
        assertEquals(null, box.count)
    }
}
