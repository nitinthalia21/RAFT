"""
Shared ReportLab helpers for RAFT Core design / review PDFs.
Same visual style as generate_evidence_export_pdf.py.
"""
from xml.sax.saxutils import escape
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.lib import colors
from reportlab.platypus import (
    SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, Preformatted,
    PageBreak, HRFlowable, ListFlowable, ListItem, KeepTogether
)

NAVY = colors.HexColor("#1F3864")
BLUE = colors.HexColor("#2E5395")
MAX_CODE_COLS = 104

_styles = getSampleStyleSheet()
TITLE = ParagraphStyle("T", parent=_styles["Title"], fontSize=20, spaceAfter=4)
SUBTITLE = ParagraphStyle("ST", parent=_styles["Normal"], fontSize=10, textColor=colors.grey, spaceAfter=14)
H1 = ParagraphStyle("H1", parent=_styles["Heading1"], fontSize=15, spaceBefore=14, spaceAfter=8, textColor=NAVY)
H2 = ParagraphStyle("H2", parent=_styles["Heading2"], fontSize=12, spaceBefore=10, spaceAfter=5, textColor=BLUE)
BODY = ParagraphStyle("B", parent=_styles["BodyText"], fontSize=9.6, leading=13.5, spaceAfter=6)
NOTE = ParagraphStyle("N", parent=BODY, textColor=colors.HexColor("#555555"), leftIndent=10, fontSize=9)
CELL = ParagraphStyle("C", parent=BODY, fontSize=8.4, leading=10.8, spaceAfter=0)
CELL_HEAD = ParagraphStyle("CH", parent=CELL, textColor=colors.white, fontName="Helvetica-Bold")
FILEPATH = ParagraphStyle("FP", parent=BODY, fontName="Courier-Bold", fontSize=9, textColor=NAVY,
                          spaceBefore=2, spaceAfter=4)
CODE = ParagraphStyle("CODE", fontName="Courier", fontSize=7.6, leading=9.6,
                      backColor=colors.HexColor("#F4F4F4"), borderPadding=6,
                      borderColor=colors.HexColor("#DDDDDD"), borderWidth=0.5,
                      spaceBefore=4, spaceAfter=10)

SEVERITY_COLOURS = {
    "Blocker": colors.HexColor("#C00000"),
    "Major": colors.HexColor("#C55A11"),
    "Minor": colors.HexColor("#2E75B6"),
    "Nit": colors.HexColor("#7F7F7F"),
}


def c(text):
    """Inline code: escapes <, >, & and sets Courier."""
    return "<font face='Courier'>" + escape(text) + "</font>"


class PdfDoc:
    def __init__(self, out, title, subtitle, footer):
        self.out = out
        self.title = title
        self.footer = footer
        self.el = []
        self.el.append(Paragraph(escape(title), TITLE))
        self.el.append(Paragraph(subtitle, SUBTITLE))
        self.rule()

    # ------------------------------------------------------------ text
    def h1(self, text):
        self.el.append(Paragraph(text, H1))

    def h2(self, text):
        self.el.append(Paragraph(text, H2))

    def p(self, text):
        self.el.append(Paragraph(text, BODY))

    def note(self, text):
        self.el.append(Paragraph(text, NOTE))

    def filepath(self, text):
        self.el.append(Paragraph(escape(text), FILEPATH))

    def code(self, text):
        text = text.strip("\n")
        for i, line in enumerate(text.splitlines(), 1):
            if len(line) > MAX_CODE_COLS:
                print(f"WARNING code line too long ({len(line)}): {line[:60]}...")
        self.el.append(Preformatted(text, CODE))

    def bullets(self, items):
        self.el.append(ListFlowable(
            [ListItem(Paragraph(i, BODY), leftIndent=6) for i in items],
            bulletType="bullet", start="circle", leftIndent=14))

    def rule(self):
        self.el.append(HRFlowable(width="100%", thickness=0.6, color=colors.HexColor("#CCCCCC"),
                                  spaceBefore=4, spaceAfter=8))

    def page_break(self):
        self.el.append(PageBreak())

    def spacer(self, h=6):
        self.el.append(Spacer(1, h))

    # ------------------------------------------------------------ tables
    def table(self, rows, widths, colour_col=None):
        """rows[0] is the header. Cells are markup strings. colour_col colours severity cells."""
        data = []
        for r, row in enumerate(rows):
            style = CELL_HEAD if r == 0 else CELL
            data.append([Paragraph(str(cell), style) for cell in row])
        cmds = [
            ("BACKGROUND", (0, 0), (-1, 0), NAVY),
            ("GRID", (0, 0), (-1, -1), 0.5, colors.HexColor("#CCCCCC")),
            ("VALIGN", (0, 0), (-1, -1), "TOP"),
            ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, colors.HexColor("#F7F9FC")]),
            ("LEFTPADDING", (0, 0), (-1, -1), 5),
            ("RIGHTPADDING", (0, 0), (-1, -1), 5),
            ("TOPPADDING", (0, 0), (-1, -1), 4),
            ("BOTTOMPADDING", (0, 0), (-1, -1), 4),
        ]
        if colour_col is not None:
            for r, row in enumerate(rows[1:], 1):
                colour = SEVERITY_COLOURS.get(row[colour_col])
                if colour:
                    cmds.append(("BACKGROUND", (colour_col, r), (colour_col, r), colour))
                    data[r][colour_col] = Paragraph(row[colour_col], CELL_HEAD)
        t = Table(data, colWidths=widths, repeatRows=1)
        t.setStyle(TableStyle(cmds))
        self.el.append(t)
        self.spacer(8)

    def keep(self, flowables):
        self.el.append(KeepTogether(flowables))

    # ------------------------------------------------------------ build
    def build(self):
        footer = self.footer

        def on_page(canvas, doc):
            canvas.saveState()
            canvas.setFont("Helvetica", 7.5)
            canvas.setFillColor(colors.grey)
            canvas.drawString(16 * mm, 9 * mm, footer)
            canvas.drawRightString(A4[0] - 16 * mm, 9 * mm, f"Page {doc.page}")
            canvas.restoreState()

        doc = SimpleDocTemplate(self.out, pagesize=A4, topMargin=16 * mm, bottomMargin=16 * mm,
                                leftMargin=16 * mm, rightMargin=16 * mm,
                                title=self.title, author="RAFT Core")
        doc.build(self.el, onFirstPage=on_page, onLaterPages=on_page)
        print("Wrote", self.out)
