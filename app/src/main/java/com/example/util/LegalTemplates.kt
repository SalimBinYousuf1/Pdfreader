package com.example.util

import com.example.R
import com.example.domain.model.PdfOrientation
import com.example.domain.model.PdfPageSizePreset
import com.example.domain.model.PdfTemplate

data class DocumentDraftPreset(
    val id: String,
    val labelRes: Int,
    val fileName: String,
    val title: String,
    val subtitle: String,
    val template: PdfTemplate,
    val pageSize: PdfPageSizePreset,
    val orientation: PdfOrientation = PdfOrientation.PORTRAIT,
    val bodyMarkdown: String
)

data class LegalClauseSnippet(
    val id: String,
    val labelRes: Int,
    val markdown: String
)

object LegalTemplates {

    val draftPresets: List<DocumentDraftPreset> = listOf(
        DocumentDraftPreset(
            id = "blank_custom",
            labelRes = R.string.preset_blank_custom,
            fileName = "Document.pdf",
            title = "",
            subtitle = "",
            template = PdfTemplate.DOCUMENT,
            pageSize = PdfPageSizePreset.A4,
            bodyMarkdown = ""
        ),
        DocumentDraftPreset(
            id = "court_motion",
            labelRes = R.string.preset_court_motion,
            fileName = "Application_Motion.pdf",
            title = "APPLICATION / MOTION FOR RELIEF",
            subtitle = "In the Court of Competent Jurisdiction • Case No. [DOCKET-NO]",
            template = PdfTemplate.LEGAL_PLEADING,
            pageSize = PdfPageSizePreset.LEGAL,
            bodyMarkdown = """
**BEFORE THE HONORABLE COURT**
**In re:** [Petitioner / Applicant Name] v. [Respondent Name]

---

## I. PRELIMINARY STATEMENT
1. The Applicant respectfully submits this formal application pursuant to applicable procedural rules seeking __immediate judicial relief__ and appropriate orders on the record.
2. Jurisdiction and venue properly lie before this Court by reason of the subject matter and residence of the parties.

## II. STATEMENT OF FACTS
- On **[Date]**, the parties executed the underlying instrument annexed hereto as __Exhibit A__.
- Despite due written notice, the non-moving party has failed to perform the stipulated obligations within the statutory period.
- Absent timely relief, the Applicant will suffer irreparable procedural and financial prejudice.

> **Certification of Counsel:** The undersigned certifies that the factual averments set forth above are supported by the record and annexed exhibits.

## III. PRAYER FOR RELIEF
WHEREFORE, the Applicant respectfully prays that this Honorable Court grant the relief requested herein and pass such further orders as justice and equity require.

---

**Submitted by:** [Counsel / Applicant Full Name]
__Bar / License No.:__ [Number]  •  **Date:** [Date]
            """.trimIndent()
        ),
        DocumentDraftPreset(
            id = "affidavit",
            labelRes = R.string.preset_affidavit,
            fileName = "Sworn_Affidavit.pdf",
            title = "SWORN AFFIDAVIT",
            subtitle = "Matter / Proceeding No. [REFERENCE-ID]",
            template = PdfTemplate.LEGAL_PLEADING,
            pageSize = PdfPageSizePreset.LEGAL,
            bodyMarkdown = """
I, **[Deponent Full Name]**, aged [Age] years, residing at **[Complete Residential Address]**, do hereby solemnly affirm and state on oath as follows:

1. That I am the __Deponent__ herein and am fully conversant with the facts and circumstances of the present matter from personal knowledge and official records.
2. That all documents and copies annexed to this Affidavit are true, correct, and unaltered reproductions of their respective originals.
3. That no part of this statement is false and nothing material has been concealed therefrom.

---

> **VERIFICATION:** Verified at **[City / Venue]** on this **[Day]** day of **[Month, Year]** that the contents of paragraphs 1 to 3 above are true and correct to the best of my knowledge and belief.

**Signature of Deponent:** ___________________________
**Before Me (Notary Public / Oath Commissioner):** ___________________________
            """.trimIndent()
        ),
        DocumentDraftPreset(
            id = "legal_notice",
            labelRes = R.string.preset_legal_notice,
            fileName = "Legal_Notice.pdf",
            title = "STATUTORY LEGAL NOTICE",
            subtitle = "WITHOUT PREJUDICE • REF: [NOTICE-ID]",
            template = PdfTemplate.DOCUMENT,
            pageSize = PdfPageSizePreset.A4,
            bodyMarkdown = """
**To:** [Recipient Name & Address]
**From:** [Advocate / Counsel Name], Counsel for **[Client Name]**

---

## SUBJECT: FORMAL NOTICE OF DEMAND & CURE
Under instructions from and on behalf of my client **[Client Name]**, I hereby serve upon you the following formal legal notice:

1. Pursuant to agreement dated **[Date]**, you undertook specific obligations which remain overdue as of the date hereof.
2. You are hereby called upon to rectify the default and remit full compliance within **fifteen (15) days** of receipt of this notice.
3. Take notice that failing compliance within the stipulated cure period, my client shall initiate appropriate civil and/or statutory proceedings at your sole risk as to __costs and consequences__.

> **Record Preservation Notice:** You are directed to preserve all correspondence, invoices, and electronic records relevant to this dispute.

---

**Signed:** [Advocate / Legal Representative]
__WITHOUT PREJUDICE TO ALL LEGAL RIGHTS & REMEDIES__
            """.trimIndent()
        ),
        DocumentDraftPreset(
            id = "agreement_nda",
            labelRes = R.string.preset_agreement_nda,
            fileName = "Mutual_NDA_Agreement.pdf",
            title = "MUTUAL NON-DISCLOSURE AGREEMENT",
            subtitle = "Effective Date: [DATE] • Confidential Commercial Instrument",
            template = PdfTemplate.DOCUMENT,
            pageSize = PdfPageSizePreset.A4,
            bodyMarkdown = """
This Mutual Non-Disclosure Agreement is entered into between **[Party A Legal Name]** and **[Party B Legal Name]**.

---

## 1. CONFIDENTIAL INFORMATION
- Includes all non-public technical, legal, financial, and proprietary records disclosed in writing or orally.
- Excludes information lawfully in the public domain or ~~previously superseded~~ expressly released in writing.

## 2. OBLIGATIONS & STANDARD OF CARE
1. Each Receiving Party shall hold Confidential Information in strict confidence using at least reasonable care.
2. Disclosure is restricted strictly to authorized personnel bound by __equivalent written confidentiality duties__.

## 3. TERM & GOVERNING LAW
This Agreement shall remain binding for **three (3) years** from the Effective Date and shall be governed by the laws of **[Jurisdiction]**.

---

**For Party A:** ______________________  |  **For Party B:** ______________________
            """.trimIndent()
        ),
        DocumentDraftPreset(
            id = "exec_brief",
            labelRes = R.string.preset_exec_brief,
            fileName = "Executive_Memorandum.pdf",
            title = "EXECUTIVE BRIEFING MEMORANDUM",
            subtitle = "Prepared for Senior Counsel & Leadership",
            template = PdfTemplate.DOCUMENT,
            pageSize = PdfPageSizePreset.LETTER,
            bodyMarkdown = """
**TO:** [Recipient / Review Committee]
**FROM:** [Author Name & Title]
**DATE:** [Date]

---

## EXECUTIVE SUMMARY
1. **Objective:** Concise overview of regulatory posture, contract deliverables, and risk mitigation strategy.
2. **Action Required:** Formal review and sign-off prior to submission deadline on **[Date]**.

## KEY FINDINGS
- Core compliance milestones verified and logged under `DOC-REF-01`.
- Deprecated clause references ~~previously flagged in draft v1~~ have been formally resolved.

> **Recommendation:** Approve final filing package with certified exhibits attached.
            """.trimIndent()
        )
    )

    val clauseSnippets: List<LegalClauseSnippet> = listOf(
        LegalClauseSnippet(
            id = "verification",
            labelRes = R.string.clause_verification,
            markdown = "> **VERIFICATION:** Verified on [Date] at [City] that the above statements are true and correct to personal knowledge and record."
        ),
        LegalClauseSnippet(
            id = "jurat",
            labelRes = R.string.clause_jurat,
            markdown = "**SWORN & SUBSCRIBED** before me on this [Day] day of [Month, Year].\n**Notary Public / Seal:** ________________________"
        ),
        LegalClauseSnippet(
            id = "service",
            labelRes = R.string.clause_service,
            markdown = "## CERTIFICATE OF SERVICE\nI hereby certify that a true and correct copy of the foregoing instrument was served upon counsel of record on **[Date]**."
        ),
        LegalClauseSnippet(
            id = "without_prejudice",
            labelRes = R.string.clause_without_prejudice,
            markdown = "**__WITHOUT PREJUDICE TO ALL RIGHTS, CLAIMS & REMEDIES__**"
        ),
        LegalClauseSnippet(
            id = "signature_block",
            labelRes = R.string.clause_signature_block,
            markdown = "---\n**Respectfully submitted,**\n**[Name], Counsel / Authorized Signatory**\n__License / Bar ID:__ [Number]  •  Date: [Date]"
        ),
        LegalClauseSnippet(
            id = "exhibit",
            labelRes = R.string.clause_exhibit,
            markdown = "**EXHIBIT [A]** — __True and Certified Copy of Original Instrument__"
        )
    )
}
