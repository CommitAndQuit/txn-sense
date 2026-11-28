package `in`.txnsense.app.parser

import `in`.txnsense.app.core.model.Channel
import `in`.txnsense.app.core.model.Direction
import `in`.txnsense.app.core.model.IncomingSms
import `in`.txnsense.app.core.model.ParseDecision
import `in`.txnsense.app.core.model.TransactionStatus
import `in`.txnsense.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FinancialSmsParserTest {
    private val parser = `in`.txnsense.app.parser.engine.TemplateEngineParser()

    @Test
    fun otp_is_rejected_even_with_amount() {
        val result = parse("OTP 123456 for INR 250 UPI transaction")

        assertEquals(ParseDecision.Reject, result.decision)
        assertEquals("no_template_match", result.ruleId)
    }

    @Test
    fun debit_without_a_currency_symbol_matches_no_template() {
        val result = parse("Your account was debited by 250 through transfer")

        assertEquals(ParseDecision.Reject, result.decision)
        assertNull(result.amountMinor)
        assertEquals(Direction.Unknown, result.direction)
    }

    @Test
    fun successful_upi_debit_is_recordable() {
        val result = parse("INR 250.50 debited from your account via UPI")

        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(25_050L, result.amountMinor)
        assertEquals(Direction.Debit, result.direction)
        assertEquals(TransactionStatus.Successful, result.status)
        assertEquals(Channel.UPI, result.channel)
        assertEquals(TransactionType.Unknown, result.transactionType)
    }

    @Test
    fun synthetic_regressions_have_literal_normalized_outcomes() {
        val cases = listOf(
            Case("UPI credit", "₹1,250.00 credited to your account via UPI", ParseDecision.Record, 125_000L, Direction.Credit, TransactionStatus.Successful, Channel.UPI, TransactionType.Unknown),
            Case("Indian grouping", "INR 1,25,000.25 debited from your account", ParseDecision.Record, 12_500_025L, Direction.Debit, TransactionStatus.Successful, Channel.Unknown, TransactionType.Unknown),
            Case("Card failure", "Rs. 10 card debit transaction declined", ParseDecision.Record, 1_000L, Direction.Debit, TransactionStatus.Failed, Channel.Card, TransactionType.MerchantPayment),
            Case("Refund", "INR 99.00 refund credited to your account", ParseDecision.Record, 9_900L, Direction.Credit, TransactionStatus.Successful, Channel.Unknown, TransactionType.Refund),
            Case("Reversal", "INR 200.00 debit transaction reversed", ParseDecision.Record, 20_000L, Direction.Debit, TransactionStatus.Reversed, Channel.Unknown, TransactionType.Reversal),
            Case("ATM withdrawal", "INR 1,000 cash withdrawn at ATM", ParseDecision.Record, 100_000L, Direction.Debit, TransactionStatus.Successful, Channel.ATM, TransactionType.CashWithdrawal),
            Case("IMPS transfer", "INR 500 debited through IMPS transfer", ParseDecision.Record, 50_000L, Direction.Debit, TransactionStatus.Successful, Channel.IMPS, TransactionType.Unknown),
            Case("NEFT transfer", "INR 600 debited through NEFT transfer", ParseDecision.Record, 60_000L, Direction.Debit, TransactionStatus.Successful, Channel.NEFT, TransactionType.Unknown),
            Case("RTGS transfer", "INR 700 debited through RTGS transfer", ParseDecision.Record, 70_000L, Direction.Debit, TransactionStatus.Successful, Channel.RTGS, TransactionType.Unknown),
            Case("Salary", "INR 50,000 salary credited to your account", ParseDecision.Record, 5_000_000L, Direction.Credit, TransactionStatus.Successful, Channel.Unknown, TransactionType.SalaryIncome),
            Case("Fee", "INR 25 fee debited from your account", ParseDecision.Record, 2_500L, Direction.Debit, TransactionStatus.Successful, Channel.Unknown, TransactionType.FeeCharge),
            Case("Merchant-less debit", "INR 750 debited from your account", ParseDecision.Record, 75_000L, Direction.Debit, TransactionStatus.Successful, Channel.Unknown, TransactionType.Unknown),
            Case("Own-account transfer", "INR 500 transferred between your own accounts", ParseDecision.Record, 50_000L, Direction.Transfer, TransactionStatus.Successful, Channel.BankTransfer, TransactionType.SelfTransfer),
            Case("Balance only", "Available balance: INR 900", ParseDecision.Reject, null, Direction.Unknown, TransactionStatus.Unknown, Channel.Unknown, TransactionType.Unknown),
            Case("Credit limit offer", "Increase your credit limit to INR 50,000 today", ParseDecision.Reject, null, Direction.Unknown, TransactionStatus.Unknown, Channel.Unknown, TransactionType.Unknown),
            Case("Excessive fraction", "INR 12.345 debited from your account", ParseDecision.NeedsReview, null, Direction.Debit, TransactionStatus.Successful, Channel.Unknown, TransactionType.Unknown),
            Case("Overflow", "INR 92233720368547758.08 debited from your account", ParseDecision.NeedsReview, null, Direction.Debit, TransactionStatus.Successful, Channel.Unknown, TransactionType.Unknown),
            Case("Transaction before balance", "INR 100 debited; available balance INR 900", ParseDecision.Record, 10_000L, Direction.Debit, TransactionStatus.Successful, Channel.Unknown, TransactionType.Unknown),
            // First match wins: the leading debit is recorded and the trailing clause is ignored.
            Case("Two movements", "INR 100 debited from your account. INR 200 credited to your account.", ParseDecision.Record, 10_000L, Direction.Debit, TransactionStatus.Successful, Channel.Unknown, TransactionType.Unknown),
            Case("Future payment", "INR 500 payment due tomorrow", ParseDecision.Reject, null, Direction.Unknown, TransactionStatus.Unknown, Channel.Unknown, TransactionType.Unknown),
            Case("Negated debit", "No transaction happened; account not debited", ParseDecision.Reject, null, Direction.Unknown, TransactionStatus.Unknown, Channel.Unknown, TransactionType.Unknown),
        )

        cases.forEach { case ->
            val result = parse(case.body)

            assertEquals(case.name, case.decision, result.decision)
            assertEquals(case.name, case.amountMinor, result.amountMinor)
            assertEquals(case.name, case.direction, result.direction)
            assertEquals(case.name, case.status, result.status)
            assertEquals(case.name, case.channel, result.channel)
            assertEquals(case.name, case.transactionType, result.transactionType)
            assertEquals(case.name, null, result.counterpartyLabel)
        }
    }

    @Test
    fun transient_input_to_string_does_not_expose_raw_sms_fields() {
        val input = IncomingSms("SYNTHETIC-SENDER", 1_700_000_000_100, "INR 300 debited from account 123456")

        assertFalse(input.toString().contains("SYNTHETIC-SENDER"))
        assertFalse(input.toString().contains("INR 300 debited from account 123456"))
    }

    private fun parse(body: String) = parser.parse(IncomingSms("SYNTHETIC-BANK", 1_700_000_000_000, body))

    @Test fun icici_account_debit_and_recipient_credit_is_one_outgoing_payment() {
        for (body in listOf(
            "ICICI Bank Acct XX000 debited for Rs 42.00 on 06-Sep-26; TEST PERSON credited. UPI:000000000000. Call 18002662 for dispute. SMS BLOCK 000 to 9215676766.",
            "ICICI BANK ACCT XX0000 debited for Rs. 42.00 on 06-Sep-26; TEST SHOP credited. UPI:000000000000."
        )) {
            val result = parse(body)
            assertEquals(ParseDecision.Record, result.decision)
            assertEquals(4200L, result.amountMinor)
            assertEquals(Direction.Debit, result.direction)
            assertEquals(TransactionStatus.Successful, result.status)
            assertEquals(Channel.UPI, result.channel)
        }
    }

    @Test fun mixed_movement_exceptions_do_not_guess_or_merge_events() {
        val start = "ICICI Bank Acct XX000 debited for Rs 42.00 on 06-Sep-26; "
        for (tail in listOf(
            "your account credited. UPI:000000000000.",
            "TEST PERSON credited. UPI:000000000000. Your account credited again.",
            "TEST PERSON credited. UPI:000000000000. INR 10 credited to your account."
        )) assertFalse(parse(start + tail).decision == ParseDecision.Record)
        assertFalse(parse("INR 42 debited and credited to your account via UPI").decision == ParseDecision.Record)
    }

    @Test fun icici_credit_and_safety_guards_are_preserved() {
        val credit = parse("Dear Customer, Acct XX000 is credited with Rs 11.00 on 06-Sep-26 from TEST PERSON. UPI:000000000000-ICICI Bank.")
        assertEquals(ParseDecision.Record, credit.decision)
        assertEquals(Direction.Credit, credit.direction)
        assertEquals(1100L, credit.amountMinor)
        val debit = "ICICI Bank Acct XX000 debited for Rs 42.00 on 06-Sep-26; TEST PERSON credited. UPI:000000000000."
        assertEquals(ParseDecision.Reject, parse("OTP 123456. $debit").decision)
        assertEquals(ParseDecision.Reject, parse(debit.replace("debited for", "will be debited for")).decision)
        assertEquals(ParseDecision.Reject, parse(debit.replace("debited for", "not debited for")).decision)
    }

    @Test fun structured_card_spend_variants_record_safe_fields() {
        for (prefix in listOf("Spent Rs.42", "Rs.42.00 spent", "Spent INR 42.00")) {
            val result = parse("$prefix On TEST Bank Card 0000 At TEST FOOD2 On 2026-09-06:13:20:14.Not You? To Block+Reissue Call 18000000000/SMS BLOCK CC 0000 to 7000000000")
            assertEquals(prefix, ParseDecision.Record, result.decision)
            assertEquals(4200L, result.amountMinor)
            assertEquals(Direction.Debit, result.direction)
            assertEquals(TransactionStatus.Successful, result.status)
            assertEquals(Channel.Card, result.channel)
            assertEquals(TransactionType.MerchantPayment, result.transactionType)
            assertEquals("••••0000", result.maskedAccountHint)
            assertEquals("TEST FOOD2", result.counterpartyLabel)
        }
    }

    @Test fun card_spend_rejects_prompts_negation_and_otp() {
        for (body in listOf(
            "Spend Rs.42 On TEST Bank Card 0000 At TEST FOOD On 2026-09-06 to earn rewards",
            "If you spent Rs.42 On TEST Bank Card 0000 At TEST FOOD On 2026-09-06",
            "You have not spent Rs.42 On TEST Bank Card 0000 At TEST FOOD On 2026-09-06",
            "Spent Rs.42 on groceries this month",
            "Spent Rs.42 On TEST Bank Card 1234567890123456 At TEST FOOD On 2026-09-06"
        )) assertEquals(body, ParseDecision.Reject, parse(body).decision)
    }

    @Test fun inline_security_footer_is_not_transaction_evidence() {
        val result = parse("Spent Rs.42 On TEST Bank Card XX0000 At TEST FOOD On 2026-09-06.Not You? UPI payment failed INR 500")
        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(4200L, result.amountMinor)
        assertEquals(Channel.Card, result.channel)
        assertEquals(TransactionStatus.Successful, result.status)
    }

    @Test fun card_spend_records_the_matched_layout_and_ignores_trailing_clauses() {
        val result = parse("Spent Rs.42 On TEST Bank Card 0000 At TEST FOOD On 2026-09-06. INR 43 also charged")
        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(4200L, result.amountMinor)
        assertEquals(Direction.Debit, result.direction)
    }

    @Test fun scheduled_messages_and_credit_limits_are_not_completed_transactions() {
        listOf("INR 250 will be debited tomorrow", "Your credit limit is INR 50000", "Credit balance INR 900", "INR 100 payment request").forEach {
            assertEquals(it, ParseDecision.Reject, parse(it).decision)
        }
        assertEquals(ParseDecision.Reject, parse("Your refund of INR 250 is received").decision)
    }

    @Test fun balance_abbreviations_are_not_transaction_amounts() {
        listOf("AvlBal", "Avl Bal", "Avail. Bal", "Available balance").forEach { label ->
            val result = parse("Your account is credited with INR 7.00 by UPI; $label: Rs1234.56 - TEST BANK")
            assertEquals(label, ParseDecision.Record, result.decision)
            assertEquals(label, 700L, result.amountMinor)
            assertEquals(Direction.Credit, result.direction)
            assertEquals(TransactionStatus.Successful, result.status)
            assertEquals(Channel.UPI, result.channel)
        }
        // Templates are anchored at the start of the message, so a balance-first layout is unknown.
        val balanceFirst = parse("Balance INR 900; INR 42 debited")
        assertEquals(ParseDecision.Reject, balanceFirst.decision)
        assertNull(balanceFirst.amountMinor)
    }

    @Test fun structured_sent_payment_is_a_debit_with_safe_fields() {
        val result = parse("Sent Rs.42.00\nFrom HDFC Bank A/C *0000\nTo TEST PERSON\nOn 01/01/26\nRef 000000000000\nNot You?\nSMS BLOCK UPI to 0000000000")
        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(4200L, result.amountMinor)
        assertEquals(Direction.Debit, result.direction)
        assertEquals(TransactionStatus.Successful, result.status)
        assertEquals("••••0000", result.maskedAccountHint)
        assertEquals("TEST PERSON", result.counterpartyLabel)
        // A security footer alone does not establish the payment channel.
        assertEquals(Channel.Unknown, result.channel)
    }

    @Test fun sent_word_alone_is_not_payment_evidence() {
        listOf("Sent Rs.42 voucher to your email", "We sent Rs.42 offer details", "Sent Rs.42.00\nTo TEST PERSON").forEach {
            assertEquals(it, ParseDecision.Reject, parse(it).decision)
        }
    }

    @Test fun two_candidate_amounts_are_not_a_known_layout() {
        val result = parse("INR 42 or INR 43 credited via UPI")
        assertEquals(ParseDecision.Reject, result.decision)
        assertNull(result.amountMinor)
    }

    @Test fun masked_hints_do_not_export_full_or_conflicting_accounts() {
        assertEquals("••••0000", parse("INR 42 debited from account XX0000").maskedAccountHint)
        assertNull(parse("INR 42 debited from account 123456789012").maskedAccountHint)
        assertNull(parse("INR 42 transferred between your own accounts XX0000 and card XX9999").maskedAccountHint)
        assertNull(parse("INR 42 debited from account XX00001").maskedAccountHint)
    }

    @Test fun balance_only_and_security_messages_remain_rejected() {
        listOf("AvlBal: Rs1234.56", "Avail. Bal INR 42", "Not You? SMS BLOCK UPI to 0000000000").forEach {
            assertEquals(it, ParseDecision.Reject, parse(it).decision)
        }
        assertEquals(ParseDecision.Reject, parse("OTP 123456\nSent Rs.42.00\nFrom TEST Bank A/C *0000\nTo TEST PERSON").decision)
        assertEquals(ParseDecision.Reject, parse("INR 42 will be credited tomorrow; AvlBal Rs1234").decision)
    }

    @Test fun a_movement_stands_even_when_the_security_footer_carries_an_otp() {
        val result = parse("INR 42 debited\nNot You?\nOTP 123456 for verification")
        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(4200L, result.amountMinor)
    }

    @Test fun bank_registry_detects_slice_senders() {
        assertEquals("SLICE", `in`.txnsense.app.core.BankRegistry.detect("AD-SLCEIT-S"))
        assertEquals("SLICE", `in`.txnsense.app.core.BankRegistry.detect("AD-SLCBNK-S"))
    }

    @Test fun slice_credit_card_and_account_upi_layouts_are_recorded() {
        val card = parse("Rs. 40 spent on your credit card xx0000 at TEST SHOP on 17-Oct-26 (UPI Ref: 000000000001). Not you? Call 080-0000-0000 - slice")
        assertEquals(ParseDecision.Record, card.decision)
        assertEquals(4000L, card.amountMinor)
        assertEquals(Direction.Debit, card.direction)
        assertEquals(Channel.CreditCard, card.channel)
        assertEquals("••••0000", card.maskedAccountHint)
        assertEquals("TEST SHOP", card.counterpartyLabel)
        assertEquals("SLICE", card.bankName)

        val account = parse("Rs. 2,548.55 sent from a/c xx0000 on 22-Nov-26 to CRED Club (UPI Ref: 000000000002). Not you? Call 08000000000 - slice")
        assertEquals(ParseDecision.Record, account.decision)
        assertEquals(254_855L, account.amountMinor)
        assertEquals(Direction.Debit, account.direction)
        assertEquals(Channel.UPI, account.channel)
        assertEquals(TransactionType.CardRepayment, account.transactionType)
        assertEquals("••••0000", account.maskedAccountHint)
        assertEquals("CRED Club", account.counterpartyLabel)
        assertEquals("SLICE", account.bankName)
    }

    @Test fun slice_credit_card_spend_records_credit_card_channel_and_merchant() {
        val input = IncomingSms(
            "AD-SLCBNK-S",
            1_700_000_000_000,
            "Rs. 70 spent on your credit card xx6364 at Hemraj saw on 05-Oct-26 (UPI Ref: 627867327537). Not you? Call 080-4832-9999 - slice"
        )
        val result = parser.parse(input)
        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(7000L, result.amountMinor)
        assertEquals(Direction.Debit, result.direction)
        assertEquals(TransactionStatus.Successful, result.status)
        assertEquals(Channel.CreditCard, result.channel)
        assertEquals(TransactionType.MerchantPayment, result.transactionType)
        assertEquals("SLICE", result.bankName)
        assertEquals("••••6364", result.maskedAccountHint)
        assertEquals("Hemraj saw", result.counterpartyLabel)
    }

    @Test fun slice_account_upi_debits_handle_via_upi_ref_id_avl_bal_and_special_payees() {
        val r1 = parser.parse(IncomingSms(
            "AX-SLCEIT-T",
            1_700_000_000_000,
            "Rs. 360 sent from A/c xx1600 on 03-Jan-26 to SHANTHA N via UPI (Ref ID: 636904185819). Avl. Bal. Rs. 10,889.44. Not you? Call 080-4832-9999 - slice"
        ))
        assertEquals(ParseDecision.Record, r1.decision)
        assertEquals(36_000L, r1.amountMinor)
        assertEquals(Direction.Debit, r1.direction)
        assertEquals(Channel.UPI, r1.channel)
        assertEquals(TransactionType.MerchantPayment, r1.transactionType)
        assertEquals("SLICE", r1.bankName)
        assertEquals("••••1600", r1.maskedAccountHint)
        assertEquals("SHANTHA N", r1.counterpartyLabel)

        val r2 = parser.parse(IncomingSms(
            "AD-SLCEIT-S",
            1_700_000_000_000,
            "Rs. 500 sent from a/c xx1600 on 01-Jan-26 to bhaskarkishor23@okicici via UPI (Ref ID: 123456789012). Avl. Bal. Rs. 5,000.00. Not you? Call 080-4832-9999 - slice"
        ))
        assertEquals(ParseDecision.Record, r2.decision)
        assertEquals(50_000L, r2.amountMinor)
        assertEquals(Direction.Debit, r2.direction)
        assertEquals(Channel.UPI, r2.channel)
        assertEquals("SLICE", r2.bankName)
        assertEquals("••••1600", r2.maskedAccountHint)
        assertEquals("bhaskarkishor23@okicici", r2.counterpartyLabel)

        val r3 = parser.parse(IncomingSms(
            "AD-SLCBNK-S",
            1_700_000_000_000,
            "Rs. 100 sent from a/c xx1600 on 23-Jun-26 to TUSHAR KAPADIA S/O ARVIND KAPA (UPI Ref: 654032017967). Not you? Call 08048329999 - slice"
        ))
        assertEquals(ParseDecision.Record, r3.decision)
        assertEquals(10_000L, r3.amountMinor)
        assertEquals(Direction.Debit, r3.direction)
        assertEquals(Channel.UPI, r3.channel)
        assertEquals("SLICE", r3.bankName)
        assertEquals("••••1600", r3.maskedAccountHint)
        assertEquals("TUSHAR KAPADIA S/O ARVIND KAPA", r3.counterpartyLabel)
    }

    @Test fun slice_account_upi_credit_is_parsed_as_p2p_transfer() {
        val input = IncomingSms(
            "AD-SLCEIT-T",
            1_700_000_000_000,
            "Rs. 10,000 received in slice A/c xx1600 on 02-Jan-26 from BHASKAR KISHOR via UPI (Ref ID: 600256120880). Avl. Bal. Rs. 10,000.00 - slice"
        )
        val result = parser.parse(input)
        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(1_000_000L, result.amountMinor)
        assertEquals(Direction.Credit, result.direction)
        assertEquals(TransactionStatus.Successful, result.status)
        assertEquals(Channel.UPI, result.channel)
        assertEquals(TransactionType.P2PTransfer, result.transactionType)
        assertEquals("SLICE", result.bankName)
        assertEquals("••••1600", result.maskedAccountHint)
        assertEquals("BHASKAR KISHOR", result.counterpartyLabel)
    }

    @Test fun slice_credit_card_repayment_received_is_recorded() {
        val input = IncomingSms(
            "VA-SLCBNK-T",
            1_700_000_000_000,
            "Repayment of Rs.2,548.55 received for the slice credit card. The amount has been credited to your card account - slice"
        )
        val result = parser.parse(input)
        assertEquals(ParseDecision.Record, result.decision)
        assertEquals(254_855L, result.amountMinor)
        assertEquals(Direction.Credit, result.direction)
        assertEquals(TransactionStatus.Successful, result.status)
        assertEquals(Channel.CreditCard, result.channel)
        assertEquals(TransactionType.CardRepayment, result.transactionType)
        assertEquals("SLICE", result.bankName)
    }

    private data class Case(
        val name: String,
        val body: String,
        val decision: ParseDecision,
        val amountMinor: Long?,
        val direction: Direction,
        val status: TransactionStatus,
        val channel: Channel,
        val transactionType: TransactionType,
    )
}
