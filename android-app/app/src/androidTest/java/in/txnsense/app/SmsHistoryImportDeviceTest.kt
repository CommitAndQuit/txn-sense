package `in`.txnsense.app

import android.Manifest
import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import `in`.txnsense.app.core.model.*
import `in`.txnsense.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * On-device automated integration test for SMS history import.
 *
 * This test:
 * 1. Locates the pushed sample `sms-history.txt` on the connected device / emulator.
 * 2. Runs the import pipeline via [FileHistoricalSmsSource] and [TransactionRepository].
 * 3. Commits transactions into the encrypted [FinanceDatabase] (Room + SQLCipher).
 * 4. Queries and asserts financial records directly from the database and repository.
 * 5. Verifies financial integrity: non-null positive amounts, currencies, channels,
 *    debit vs credit counts, discovered payment methods, and import batch metadata.
 */
class SmsHistoryImportDeviceTest {

    private val tag = "SmsHistoryImportTest"
    private lateinit var targetContext: Context

    @Before
    fun setUp() {
        targetContext = ApplicationProvider.getApplicationContext()
        // Ensure READ_SMS permission is granted to allow historical SMS reading
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
            targetContext.packageName,
            Manifest.permission.READ_SMS
        )
    }

    /**
     * Resolves the pushed `sms-history.txt` file from potential device locations:
     * - App external files dir (/sdcard/Android/data/in.txnsense.app/files/)
     * - /data/local/tmp/
     * - App internal files dir
     */
    private fun findSmsHistoryFile(): File {
        val candidates = listOf(
            File(targetContext.getExternalFilesDir(null), "sms-history.txt"),
            File("/data/local/tmp/sms-history.txt"),
            File(targetContext.filesDir, "sms-history.txt"),
            File("/sdcard/Android/data/${targetContext.packageName}/files/sms-history.txt"),
            File(targetContext.cacheDir, "sms-history.txt")
        )

        val file = candidates.firstOrNull { it.exists() && it.canRead() && it.length() > 0 }
        assertNotNull(
            "sms-history.txt sample file not found or empty on device!\n" +
                "Push it to the device using adb:\n" +
                "  adb push sms-history.txt /sdcard/Android/data/${targetContext.packageName}/files/sms-history.txt\n" +
                "Checked locations:\n" +
                candidates.joinToString("\n") { " - ${it.absolutePath} (exists=${it.exists()})" },
            file
        )
        return file!!
    }

    /**
     * Finds the latest message timestamp in the export to anchor the 3-month import window
     * relative to the dataset, making the test resilient regardless of current wall-clock time.
     */
    private fun findLatestTimestamp(file: File): Long {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val header = Regex("^(?:Received from|Sent to) (\\S+) on (\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2})\\s*$")
        var maxMillis = 0L

        file.forEachLine { line ->
            val match = header.find(line)
            if (match != null) {
                val millis = runCatching { fmt.parse(match.groupValues[2])?.time ?: 0L }.getOrDefault(0L)
                if (millis > maxMillis) maxMillis = millis
            }
        }
        return if (maxMillis > 0L) maxMillis else System.currentTimeMillis()
    }

    @Test
    fun testPushSmsHistoryAndVerifyFinancialEntriesInDatabase() = runBlocking {
        val smsFile = findSmsHistoryFile()
        log("Found sample SMS file at: ${smsFile.absolutePath} (${smsFile.length()} bytes)")

        val latestTimestamp = findLatestTimestamp(smsFile)
        val sampleDate = LocalDate.ofInstant(Instant.ofEpochMilli(latestTimestamp), ZoneId.systemDefault())
        log("Latest timestamp in sample SMS: $latestTimestamp ($sampleDate)")

        // 3-month window relative to sample data
        val window = ImportWindow.lastThreeMonths(latestTimestamp)
        log("Import window: start=${window.start} end=${window.end}")

        // Create an isolated encrypted database for this test run
        val testDbName = "import_test_${UUID.randomUUID()}"
        val repo = TransactionRepository(targetContext, testDbName)

        try {
            val source = FileHistoricalSmsSource(smsFile)

            // Step 1: Preview import
            log("Running preview import...")
            var scannedCount = 0
            val preview = repo.previewImport(source, now = latestTimestamp, progress = { scannedCount = it }, window = window)

            log("Preview complete: scanned=${preview.scanned}, ready=${preview.ready}, " +
                "ignored=${preview.ignored}, duplicates=${preview.duplicates}")

            assertTrue("Expected scanned messages > 0, got ${preview.scanned}", preview.scanned > 0)
            assertTrue("Expected parsed ready transactions > 0, got ${preview.ready}", preview.ready > 0)
            assertTrue("Expected candidate transactions list to be non-empty", preview.candidates.isNotEmpty())

            // Verify candidates in preview have valid financial fields before commit
            val validDirections = setOf(Direction.Debit.name, Direction.Credit.name, Direction.Transfer.name)
            for (candidate in preview.candidates) {
                val row = candidate.row
                assertNotNull("Transaction amount must not be null", row.amountMinor)
                assertTrue("Transaction amount must be positive, got ${row.amountMinor}", row.amountMinor!! > 0L)
                assertTrue("Direction must be valid (Debit, Credit, Transfer), got ${row.direction}",
                    row.direction in validDirections)
                assertEquals("Currency must be INR", "INR", row.currency)
                assertNotNull("Source fingerprint must not be null", row.sourceFingerprint)
            }

            // Step 2: Commit import to database
            log("Committing ${preview.ready} transactions to database...")
            val commitResult = repo.commitImport(preview)

            log("Commit complete: inserted=${commitResult.inserted}, duplicates=${commitResult.duplicates}")
            assertTrue("Expected inserted transactions > 0", commitResult.inserted > 0)
            assertEquals("Inserted count must match preview total rows count", preview.rows.size, commitResult.inserted)

            // Step 3: Verify database records via Repository APIs
            val snapshot = repo.snapshot(today = sampleDate)
            log("Ledger snapshot returned ${snapshot.rows.size} rows")
            assertFalse("Ledger rows in database must not be empty", snapshot.rows.isEmpty())

            val debits = snapshot.rows.filter { it.direction == Direction.Debit.name }
            val credits = snapshot.rows.filter { it.direction == Direction.Credit.name }
            log("DB Financial Breakdown: ${debits.size} debits, ${credits.size} credits")

            assertTrue("Database must contain debit transactions", debits.isNotEmpty())
            assertTrue("Database must contain credit transactions", credits.isNotEmpty())

            // Verify import batch record in DB
            val latestBatch = repo.latestImport()
            assertNotNull("Import batch entity must be present in DB", latestBatch)
            assertEquals("Batch inserted count must match committed count", commitResult.inserted, latestBatch!!.inserted)

            // Verify discovered payment methods in DB
            val discoveredMethods = repo.discoveredMethods()
            log("Discovered ${discoveredMethods.size} payment methods from imported transactions")
            assertTrue("Expected at least one payment method to be discovered", discoveredMethods.isNotEmpty())

            // Step 4: Verify directly via raw Room / SQLCipher database connection
            val dbFile = targetContext.getDatabasePath("$testDbName.db")
            assertTrue("SQLCipher database file must exist on disk at ${dbFile.absolutePath}", dbFile.exists())

            val secrets = DeviceSecrets(targetContext, testDbName)
            val directDb = FinanceDatabase.open(targetContext, secrets.databasePassphrase(true), "$testDbName.db")
            try {
                val directTransactions = directDb.transactions().latest()
                log("Direct SQLCipher query returned ${directTransactions.size} transactions")
                assertTrue("Direct DB query must return rows", directTransactions.isNotEmpty())

                // Detailed verification of every single entity in DB
                var totalDebitMinor = 0L
                var totalCreditMinor = 0L
                var totalTransferMinor = 0L
                var transferCount = 0
                val channels = mutableSetOf<String>()
                val bankNames = mutableSetOf<String>()

                for (txn in directTransactions) {
                    assertNotNull("DB entity amountMinor must not be null", txn.amountMinor)
                    assertTrue("DB entity amountMinor must be > 0", txn.amountMinor!! > 0L)
                    assertTrue("DB direction must be valid (Debit, Credit, Transfer), got ${txn.direction}",
                        txn.direction in validDirections)
                    assertEquals("DB currency must be INR", "INR", txn.currency)
                    assertEquals("DB importBatchId must match commit batch ID", commitResult.batchId, txn.importBatchId)
                    assertEquals("DB sourceType must be SMS", SourceType.SMS.name, txn.sourceType)
                    assertNotNull("DB sourceFingerprint must not be null", txn.sourceFingerprint)

                    when (txn.direction) {
                        "Debit" -> totalDebitMinor += txn.amountMinor!!
                        "Credit" -> totalCreditMinor += txn.amountMinor!!
                        "Transfer" -> {
                            transferCount++
                            totalTransferMinor += txn.amountMinor!!
                        }
                    }
                    channels.add(txn.channel)
                    txn.bankName?.let { bankNames.add(it) }
                }

                // Step 5: Log complete verification summary
                printReport(
                    file = smsFile,
                    scanned = preview.scanned,
                    inserted = commitResult.inserted,
                    debitCount = debits.size,
                    totalDebitMinor = totalDebitMinor,
                    creditCount = credits.size,
                    totalCreditMinor = totalCreditMinor,
                    transferCount = transferCount,
                    totalTransferMinor = totalTransferMinor,
                    channels = channels,
                    banks = bankNames,
                    batchId = commitResult.batchId
                )

            } finally {
                directDb.close()
            }

        } finally {
            repo.eraseAll()
            repo.close()
        }
    }

    private fun log(message: String) {
        Log.i(tag, message)
        println("[$tag] $message")
    }

    private fun printReport(
        file: File,
        scanned: Int,
        inserted: Int,
        debitCount: Int,
        totalDebitMinor: Long,
        creditCount: Int,
        totalCreditMinor: Long,
        transferCount: Int,
        totalTransferMinor: Long,
        channels: Set<String>,
        banks: Set<String>,
        batchId: String
    ) {
        val sep = "=".repeat(65)
        val report = buildString {
            appendLine()
            appendLine(sep)
            appendLine("           SMS IMPORT FINANCIAL DATABASE VERIFICATION REPORT")
            appendLine(sep)
            appendLine("Sample file:             ${file.absolutePath} (${file.length()} bytes)")
            appendLine("Batch ID:                $batchId")
            appendLine("Total messages scanned:  $scanned")
            appendLine("Financial entries in DB: $inserted")
            appendLine("  - Debits:              $debitCount (Total: ₹${"%.2f".format(totalDebitMinor / 100.0)})")
            appendLine("  - Credits:             $creditCount (Total: ₹${"%.2f".format(totalCreditMinor / 100.0)})")
            if (transferCount > 0) {
                appendLine("  - Transfers:           $transferCount (Total: ₹${"%.2f".format(totalTransferMinor / 100.0)})")
            }
            appendLine("Channels parsed:         ${channels.joinToString(", ")}")
            appendLine("Banks recognized:        ${banks.joinToString(", ")}")
            appendLine("Database integrity:      VERIFIED (All entries valid in SQLCipher DB)")
            appendLine(sep)
        }
        log(report)
    }
}
