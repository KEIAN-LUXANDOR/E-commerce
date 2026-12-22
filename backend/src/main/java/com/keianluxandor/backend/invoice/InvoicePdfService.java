package com.keianluxandor.backend.invoice;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.keianluxandor.backend.address.Countries;
import com.keianluxandor.backend.auth.AuthUser;
import com.keianluxandor.backend.common.ConflictException;
import com.keianluxandor.backend.common.NotFoundException;
import com.keianluxandor.backend.order.CustomerOrder;
import com.keianluxandor.backend.order.InvoiceIssuer;
import com.keianluxandor.backend.order.OrderEmailService;
import com.keianluxandor.backend.order.OrderItem;
import com.keianluxandor.backend.order.OrderRepository;
import com.keianluxandor.backend.order.OrderStatus;
import com.keianluxandor.backend.order.ShippingAddress;
import com.keianluxandor.backend.user.Role;
import com.keianluxandor.backend.user.User;
import com.keianluxandor.backend.user.UserRepository;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;

// The invoice PDF for a paid order. The customer downloads their own; an admin can download any.
// Design: ivory page, gold double-rule frame, logo on top, hairline tables (see the "Keian Luxandor
// invoice redesign" canvas). Seller details come from settings (INVOICE_*), so they can change
// without a new release.
@Service
public class InvoicePdfService {

    public record InvoicePdf(String invoiceNumber, byte[] bytes) {
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Kolkata"));

    // Brand colours
    private static final Color IVORY = new Color(0xFB, 0xF9, 0xF4);
    private static final Color GREEN = new Color(0x1F, 0x3A, 0x33);
    private static final Color GOLD = new Color(0xB7, 0x9A, 0x64);
    private static final Color GOLD_TEXT = new Color(0x7A, 0x5F, 0x31);
    private static final Color RULE = new Color(0xE2, 0xD8, 0xC3);
    private static final Color INK = new Color(0x1C, 0x1C, 0x1A);
    private static final Color BODY = new Color(0x3A, 0x3A, 0x36);
    private static final Color MUTED = new Color(0x5E, 0x5E, 0x5A);

    // Fonts (built-in PDF fonts: Times for the serif headings, Helvetica for the text)
    private static final Font SERIF_TITLE = FontFactory.getFont(FontFactory.TIMES_ROMAN, 28, Font.NORMAL, GREEN);
    private static final Font SERIF_ITEM = FontFactory.getFont(FontFactory.TIMES_BOLD, 13, Font.NORMAL, GREEN);
    private static final Font SERIF_AMOUNT = FontFactory.getFont(FontFactory.TIMES_BOLD, 12.5f, Font.NORMAL, INK);
    private static final Font SERIF_TOTAL = FontFactory.getFont(FontFactory.TIMES_BOLD, 20, Font.NORMAL, GREEN);
    private static final Font SERIF_NO = FontFactory.getFont(FontFactory.TIMES_ROMAN, 12, Font.NORMAL, GOLD_TEXT);
    private static final Font SERIF_PROMISE = FontFactory.getFont(FontFactory.TIMES_BOLD, 12, Font.NORMAL, GREEN);
    private static final Font SERIF_THANKS = FontFactory.getFont(FontFactory.TIMES_ITALIC, 19, Font.NORMAL, GREEN);
    private static final Font LABEL = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7, Font.NORMAL, GOLD_TEXT);
    private static final Font LABEL_GREEN = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, Font.NORMAL, GREEN);
    private static final Font NAME = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Font.NORMAL, INK);
    private static final Font TEXT = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Font.NORMAL, BODY);
    private static final Font TEXT_INK = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Font.NORMAL, INK);
    private static final Font TEXT_BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Font.NORMAL, INK);
    private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, MUTED);
    private static final Font SMALL_BODY = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, BODY);
    private static final Font FOOTER = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Font.NORMAL, MUTED);

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final InvoiceIssuer invoiceIssuer;
    private final JdbcTemplate jdbc;
    private final String sellerName;
    private final String sellerAddress;
    private final String sellerPhone;
    private final String sellerEmail;
    private final String website;
    private final String hours;
    private final String tagline;
    private final String gstin;
    private final String iec;
    private final String hsn;
    private final String taxNote;
    private final int returnDays;
    private final byte[] logo;

    public InvoicePdfService(OrderRepository orderRepository, UserRepository userRepository,
                             InvoiceIssuer invoiceIssuer, JdbcTemplate jdbc,
                             @Value("${app.invoice.seller-name:Keian Luxandor Private Limited}") String sellerName,
                             @Value("${app.invoice.seller-address:}") String sellerAddress,
                             @Value("${app.invoice.phone:}") String sellerPhone,
                             @Value("${app.invoice.email:}") String sellerEmail,
                             @Value("${app.invoice.website:keianluxandor.in}") String website,
                             @Value("${app.invoice.hours:}") String hours,
                             @Value("${app.invoice.tagline:Fine lab-grown diamonds}") String tagline,
                             @Value("${app.invoice.gstin:}") String gstin,
                             @Value("${app.invoice.iec:}") String iec,
                             @Value("${app.invoice.hsn:}") String hsn,
                             @Value("${app.invoice.tax-note:}") String taxNote,
                             @Value("${app.invoice.return-days:7}") int returnDays) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.invoiceIssuer = invoiceIssuer;
        this.jdbc = jdbc;
        this.sellerName = sellerName;
        this.sellerAddress = sellerAddress;
        this.sellerPhone = sellerPhone;
        this.sellerEmail = sellerEmail;
        this.website = website;
        this.hours = hours;
        this.tagline = tagline;
        this.gstin = gstin;
        this.iec = iec;
        this.hsn = hsn;
        this.taxNote = taxNote;
        this.returnDays = returnDays;
        this.logo = readLogo();
    }

    @Transactional
    public InvoicePdf forOrder(String orderNumber, AuthUser user) {
        // Lock the order: if the invoice number is missing it is issued now, exactly once
        CustomerOrder order = orderRepository.findByOrderNumberForUpdate(orderNumber)
                .filter(o -> user.role() == Role.ADMIN || o.getUserId().equals(user.id()))
                .orElseThrow(() -> new NotFoundException("Order not found."));   // someone else's order: same answer
        if (order.getPaidAt() == null || order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            throw new ConflictException("The invoice is available once the order has been paid.");
        }
        invoiceIssuer.issueIfMissing(order.getId());
        record Issued(String number, Instant at) {
        }
        Issued issued = jdbc.queryForObject("SELECT invoice_number, issued_at FROM invoices WHERE order_id = ?",
                (rs, i) -> new Issued(rs.getString(1), rs.getTimestamp(2).toInstant()), order.getId());
        User customer = userRepository.findById(order.getUserId()).orElse(null);
        ResultSetExtractor<String> firstValue = rs -> rs.next() ? rs.getString(1) : null;
        String paymentRef = jdbc.query(
                "SELECT provider_payment_id FROM payments WHERE order_id = ? AND status = 'PAID' LIMIT 1",
                firstValue, order.getId());
        return new InvoicePdf(issued.number(), render(order, customer, issued.number(), issued.at(), paymentRef));
    }

    private byte[] render(CustomerOrder order, User customer, String invoiceNumber, Instant issuedAt,
                          String paymentRef) {
        String currency = order.getCurrency();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 40, 70);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new PageDecor(footerLine()));
        doc.open();

        // ---- Logo and tagline
        if (logo != null) {
            try {
                Image img = Image.getInstance(logo);
                img.scaleToFit(190, 62);
                img.setAlignment(Image.ALIGN_CENTER);
                doc.add(img);
            } catch (Exception e) {   // a broken logo file never stops the invoice
                doc.add(centered(new Phrase(sellerName.toUpperCase(Locale.ROOT), SERIF_TITLE), 0));
            }
        } else {
            doc.add(centered(new Phrase(sellerName.toUpperCase(Locale.ROOT), SERIF_TITLE), 0));
        }
        doc.add(centered(spaced(tagline.toUpperCase(Locale.ROOT), LABEL, 2.5f), 4));
        doc.add(goldRule(10, 12));

        // ---- Title and invoice numbers
        PdfPTable head = table(new float[] {1.1f, 1.4f});
        PdfPCell title = blank();
        title.addElement(new Paragraph("Tax Invoice", SERIF_TITLE));
        Paragraph original = new Paragraph(spaced("ORIGINAL FOR RECIPIENT", SMALL, 1.2f));
        original.setSpacingBefore(2);
        title.addElement(original);
        head.addCell(title);
        PdfPTable meta = table(new float[] {1, 1.35f, 0.95f, 1.1f});
        meta.addCell(text("Invoice no.", SMALL, Element.ALIGN_LEFT));
        meta.addCell(text(invoiceNumber, TEXT_BOLD, Element.ALIGN_LEFT));
        meta.addCell(text("Order no.", SMALL, Element.ALIGN_LEFT));
        meta.addCell(text(order.getOrderNumber(), TEXT_BOLD, Element.ALIGN_LEFT));
        meta.addCell(text("Invoice date", SMALL, Element.ALIGN_LEFT));
        meta.addCell(text(DATE.format(issuedAt), TEXT_INK, Element.ALIGN_LEFT));
        meta.addCell(text("Order date", SMALL, Element.ALIGN_LEFT));
        meta.addCell(text(DATE.format(order.getCreatedAt()), TEXT_INK, Element.ALIGN_LEFT));
        PdfPCell metaCell = blank();
        metaCell.addElement(meta);
        metaCell.setVerticalAlignment(Element.ALIGN_BOTTOM);
        head.addCell(metaCell);
        head.setSpacingAfter(12);
        doc.add(head);

        // ---- From / Bill to / Ship to
        ShippingAddress a = order.getShippingAddress();
        PdfPTable parties = table(new float[] {1, 1, 1});
        List<String> from = new ArrayList<>();
        if (!sellerAddress.isBlank()) {
            from.add(sellerAddress.replace("\\n", "\n"));
        }
        String contact = join(" \u00B7 ", sellerPhone, sellerEmail);
        if (!contact.isBlank()) {
            from.add(contact);
        }
        String ids = join(" \u00B7 ", gstin.isBlank() ? "" : "GSTIN " + gstin, iec.isBlank() ? "" : "IEC " + iec);
        if (!ids.isBlank()) {
            from.add(ids);   // printed only when set on the server
        }
        parties.addCell(party("FROM", sellerName, from));
        String customerName = customer == null ? a.fullName() : customer.getFullName();
        List<String> bill = new ArrayList<>();
        if (customer != null) {
            bill.add(customer.getEmail());
        }
        if (a.phone() != null && !a.phone().isBlank()) {
            bill.add(a.phone());
        }
        parties.addCell(party("BILL TO", titleCase(customerName), bill));
        List<String> ship = new ArrayList<>();
        ship.add(a.line1() + (a.line2() == null || a.line2().isBlank() ? "" : ", " + a.line2()));
        StringBuilder city = new StringBuilder(a.city());
        if (a.state() != null && !a.state().isBlank()) {
            city.append(", ").append(a.state());
        }
        if (a.pincode() != null && !a.pincode().isBlank()) {
            city.append(' ').append(a.pincode());
        }
        city.append(", ").append(Countries.name(a.country()));
        ship.add(city.toString());
        parties.addCell(party("SHIP TO", titleCase(a.fullName()), ship));
        for (PdfPCell c : parties.getRows().get(0).getCells()) {
            c.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            c.setBorderColor(RULE);
            c.setBorderWidth(0.6f);
            c.setPaddingTop(10);
            c.setPaddingBottom(12);
        }
        parties.setSpacingAfter(14);
        doc.add(parties);

        // ---- The diamonds
        boolean showHsn = !hsn.isBlank();
        PdfPTable lines = showHsn
                ? table(new float[] {0.5f, 5.1f, 1.3f, 0.9f, 0.6f, 1.6f})
                : table(new float[] {0.5f, 5.6f, 1.6f, 0.6f, 1.7f});
        List<String> headers = new ArrayList<>(List.of("NO.", "THE DIAMOND", "SKU"));
        if (showHsn) {
            headers.add("HSN");
        }
        headers.add("QTY");
        headers.add("AMOUNT");
        for (int i = 0; i < headers.size(); i++) {
            int align = i == headers.size() - 1 ? Element.ALIGN_RIGHT
                    : headers.get(i).equals("QTY") ? Element.ALIGN_CENTER : Element.ALIGN_LEFT;
            PdfPCell h = new PdfPCell(spaced(headers.get(i), LABEL, 1.4f));
            h.setHorizontalAlignment(align);
            h.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            h.setBorderColor(GREEN);
            h.setBorderWidth(0.75f);
            h.setPaddingTop(7);
            h.setPaddingBottom(7);
            lines.addCell(h);
        }
        for (OrderItem item : order.getItems()) {
            lines.addCell(line(new Phrase(String.format("%02d", item.getLineNumber()), SERIF_NO), Element.ALIGN_LEFT));
            PdfPCell desc = line(null, Element.ALIGN_LEFT);
            desc.addElement(new Paragraph(item.getProductName(), SERIF_ITEM));
            for (String detail : diamondDetails(item)) {
                Paragraph p = new Paragraph(detail, detail.startsWith("IGI") || detail.startsWith("GIA")
                        || detail.startsWith("HRD") ? SMALL : TEXT);
                p.setSpacingBefore(2);
                desc.addElement(p);
            }
            lines.addCell(desc);
            lines.addCell(line(new Phrase(nullToEmpty(item.getSku()), TEXT_INK), Element.ALIGN_LEFT));
            if (showHsn) {
                lines.addCell(line(new Phrase(hsn, TEXT_INK), Element.ALIGN_LEFT));
            }
            lines.addCell(line(new Phrase("1", TEXT_INK), Element.ALIGN_CENTER));   // each diamond is one of a kind
            lines.addCell(line(new Phrase(OrderEmailService.money(item.getPricePaise(), currency), SERIF_AMOUNT),
                    Element.ALIGN_RIGHT));
        }
        doc.add(lines);

        // ---- Totals
        PdfPTable totals = table(new float[] {5.2f, 1.8f});
        total(totals, "Subtotal", OrderEmailService.money(order.getSubtotalPaise(), currency), TEXT, false);
        if (order.getDiscountPaise() > 0) {
            total(totals, "Discount" + (order.getCouponCode() == null ? "" : " (" + order.getCouponCode() + ")"),
                    "- " + OrderEmailService.money(order.getDiscountPaise(), currency), TEXT, false);
        }
        total(totals, "Insured shipping", order.getShippingPaise() == 0 ? "Complimentary"
                : OrderEmailService.money(order.getShippingPaise(), currency), TEXT, false);
        if (order.getGstPaise() > 0) {
            total(totals, "Tax", OrderEmailService.money(order.getGstPaise(), currency), TEXT, false);
        } else if (!taxNote.isBlank()) {
            total(totals, taxNote, OrderEmailService.money(0, currency), TEXT, false);
        }
        PdfPCell totalLabel = new PdfPCell(spaced("TOTAL PAID (" + currency + ")", LABEL_GREEN, 1.6f));
        totalLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
        totalLabel.setVerticalAlignment(Element.ALIGN_BOTTOM);
        PdfPCell totalValue = new PdfPCell(new Phrase(OrderEmailService.money(order.getTotalPaise(), currency),
                SERIF_TOTAL));
        totalValue.setHorizontalAlignment(Element.ALIGN_RIGHT);
        for (PdfPCell c : new PdfPCell[] {totalLabel, totalValue}) {
            c.setBorder(Rectangle.TOP);
            c.setBorderColor(GREEN);
            c.setBorderWidth(0.75f);
            c.setPaddingTop(9);
            c.setPaddingBottom(4);
            totals.addCell(c);
        }
        totals.setSpacingAfter(8);
        doc.add(totals);

        // ---- Amount in words and payment
        PdfPTable paid = table(new float[] {1.25f, 1.75f});
        Phrase words = new Phrase();
        words.add(new Chunk("Amount in words: ", TEXT));
        words.add(new Chunk(amountInWords(order.getTotalPaise(), currency), TEXT_BOLD));
        paid.addCell(text(words, Element.ALIGN_LEFT));
        Phrase pay = new Phrase();
        Phrase stamp = spaced(" PAID ", LABEL_GREEN, 1.6f);
        pay.add(stamp);
        pay.add(new Chunk("   Paid via Razorpay"
                + (paymentRef == null ? "" : " \u00B7 Ref " + paymentRef)
                + " \u00B7 " + DATE.format(order.getPaidAt()), TEXT));
        paid.addCell(text(pay, Element.ALIGN_RIGHT));
        paid.setSpacingAfter(12);
        doc.add(paid);

        // ---- Our promises
        PdfPTable promises = table(new float[] {1, 1, 1});
        promises.addCell(promise("Certified", "Delivered with its original IGI or GIA grading report", true));
        promises.addCell(promise(returnDays + "-day returns", "Begin a return from My account \u203A Orders", true));
        promises.addCell(promise("Insured delivery", "Fully insured, discreetly packaged", false));
        for (PdfPCell c : promises.getRows().get(0).getCells()) {
            c.setBorder(c.getBorder() | Rectangle.TOP | Rectangle.BOTTOM);
            c.setBorderColor(RULE);
        }
        promises.setSpacingAfter(26);
        doc.add(promises);

        // ---- Thank you
        doc.add(centered(new Phrase("Thank you for choosing Keian Luxandor.", SERIF_THANKS), 0));
        doc.add(centered(new Phrase("We hope your diamond brings you joy for a lifetime.", SMALL), 4));

        doc.close();
        return out.toByteArray();
    }

    // Grades and certificate lines for a diamond, read from its product; falls back to the order line text
    private List<String> diamondDetails(OrderItem item) {
        List<String> out = new ArrayList<>();
        List<Map<String, Object>> rows = item.getProductId() == null ? List.of() : jdbc.queryForList(
                "SELECT color, clarity, cut, polish, symmetry, fluorescence, lab, certificate_number, "
                        + "length_mm, width_mm, depth_mm, color_type, fancy_intensity, fancy_color "
                        + "FROM diamond_details WHERE product_id = ?", item.getProductId());
        if (rows.isEmpty()) {
            if (item.getDescription() != null && !item.getDescription().isBlank()) {
                out.add(item.getDescription());
            }
            return out;
        }
        Map<String, Object> d = rows.get(0);
        List<String> grades = new ArrayList<>();
        if ("FANCY".equals(d.get("color_type")) && d.get("fancy_color") != null) {
            grades.add(join(" ", nice(d.get("fancy_intensity")), nice(d.get("fancy_color"))));
        } else if (d.get("color") != null) {
            grades.add(d.get("color") + " colour");
        }
        grades.add(d.get("clarity") + " clarity");
        if (d.get("cut") != null) {
            grades.add(nice(d.get("cut")) + " cut");
        }
        grades.add(nice(d.get("polish")) + " polish");
        grades.add(nice(d.get("symmetry")) + " symmetry");
        grades.add("NONE".equals(d.get("fluorescence")) ? "No fluorescence"
                : nice(d.get("fluorescence")) + " fluorescence");
        out.add(String.join(" \u00B7 ", grades));
        String cert = d.get("certificate_number") == null ? d.get("lab") + " certified"
                : d.get("lab") + " report " + d.get("certificate_number");
        if (d.get("length_mm") != null && d.get("width_mm") != null && d.get("depth_mm") != null) {
            cert += " \u00B7 " + mm(d.get("length_mm")) + " \u00D7 " + mm(d.get("width_mm")) + " \u00D7 " + mm(d.get("depth_mm")) + " mm";
        }
        out.add(cert);
        return out;
    }

    // ---------- page frame and footer ----------

    private String footerLine() {
        List<String> parts = new ArrayList<>();
        for (String p : new String[] {website, sellerEmail, sellerPhone, hours}) {
            if (p != null && !p.isBlank()) {
                parts.add(p);
            }
        }
        return String.join("   \u00B7   ", parts);
    }

    // Ivory background, gold double frame and footer on every page
    private static final class PageDecor extends PdfPageEventHelper {
        private final String footer;

        PageDecor(String footer) {
            this.footer = footer;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            Rectangle page = document.getPageSize();
            float w = page.getWidth();
            float h = page.getHeight();

            PdfContentByte under = writer.getDirectContentUnder();
            under.saveState();
            under.setColorFill(IVORY);
            under.rectangle(0, 0, w, h);
            under.fill();
            under.restoreState();

            PdfContentByte cb = writer.getDirectContent();
            cb.saveState();
            cb.setColorStroke(GOLD);
            cb.setLineWidth(0.6f);
            cb.rectangle(16, 16, w - 32, h - 32);
            cb.stroke();
            cb.rectangle(19.5f, 19.5f, w - 39, h - 39);
            cb.stroke();
            cb.setColorStroke(RULE);
            cb.setLineWidth(0.6f);
            cb.moveTo(50, 52);
            cb.lineTo(w - 50, 52);
            cb.stroke();
            cb.restoreState();

            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(footer, FOOTER), w / 2, 38, 0);
        }
    }

    // ---------- small building blocks ----------

    private static PdfPTable table(float[] widths) {
        PdfPTable t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        return t;
    }

    private static PdfPCell blank() {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(0);
        return c;
    }

    private static PdfPCell text(String value, Font font, int align) {
        return text(new Phrase(value == null ? "" : value, font), align);
    }

    private static PdfPCell text(Phrase phrase, int align) {
        PdfPCell c = new PdfPCell(phrase);
        c.setBorder(Rectangle.NO_BORDER);
        c.setHorizontalAlignment(align);
        c.setPaddingLeft(0);
        c.setPaddingRight(0);
        c.setPaddingTop(2);
        c.setPaddingBottom(2);
        return c;
    }

    private static PdfPCell party(String label, String name, List<String> lines) {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setPaddingLeft(0);
        c.setPaddingRight(14);
        c.addElement(new Paragraph(spaced(label, LABEL, 1.8f)));
        Paragraph n = new Paragraph(name, NAME);
        n.setSpacingBefore(4);
        c.addElement(n);
        for (String line : lines) {
            Paragraph p = new Paragraph(line, TEXT);
            p.setLeading(11.5f);
            p.setSpacingBefore(1.5f);
            c.addElement(p);
        }
        return c;
    }

    private static PdfPCell line(Phrase phrase, int align) {
        PdfPCell c = phrase == null ? new PdfPCell() : new PdfPCell(phrase);
        c.setHorizontalAlignment(align);
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(RULE);
        c.setBorderWidth(0.6f);
        c.setPaddingTop(8);
        c.setPaddingBottom(10);
        return c;
    }

    private static void total(PdfPTable t, String label, String value, Font font, boolean bold) {
        t.addCell(cellRight(new Phrase(label, font)));
        t.addCell(cellRight(new Phrase(value, bold ? TEXT_BOLD : TEXT_INK)));
    }

    private static PdfPCell cellRight(Phrase p) {
        PdfPCell c = new PdfPCell(p);
        c.setBorder(Rectangle.NO_BORDER);
        c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c.setPaddingTop(3);
        c.setPaddingBottom(3);
        return c;
    }

    private static PdfPCell promise(String title, String text, boolean ruleRight) {
        PdfPCell c = new PdfPCell();
        c.setBorder(ruleRight ? Rectangle.RIGHT : Rectangle.NO_BORDER);
        c.setBorderColor(RULE);
        c.setBorderWidth(0.6f);
        c.setPaddingTop(9);
        c.setPaddingBottom(11);
        Paragraph t = new Paragraph(title, SERIF_PROMISE);
        t.setAlignment(Element.ALIGN_CENTER);
        c.addElement(t);
        Paragraph d = new Paragraph(text, SMALL_BODY);
        d.setAlignment(Element.ALIGN_CENTER);
        d.setSpacingBefore(2);
        c.addElement(d);
        return c;
    }

    private static Paragraph centered(Phrase phrase, float spacingBefore) {
        Paragraph p = new Paragraph(phrase);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingBefore(spacingBefore);
        return p;
    }

    private static Phrase spaced(String text, Font font, float spacing) {
        Chunk k = new Chunk(text, font);
        k.setCharacterSpacing(spacing);
        Phrase c = new Phrase(k);
        return c;
    }

    // A thin gold rule across the page
    private static PdfPTable goldRule(float before, float after) {
        PdfPTable t = table(new float[] {1});
        PdfPCell c = new PdfPCell(new Phrase(" ", FOOTER));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(GOLD);
        c.setBorderWidth(0.6f);
        c.setFixedHeight(4);
        t.addCell(c);
        t.setSpacingBefore(before);
        t.setSpacingAfter(after);
        return t;
    }

    private static byte[] readLogo() {
        ClassPathResource resource = new ClassPathResource("invoice/logo.png");
        if (!resource.exists()) {
            return null;
        }
        try (InputStream in = resource.getInputStream()) {
            return trimTransparent(in.readAllBytes());
        } catch (IOException e) {
            return null;
        }
    }

    // Cuts away (almost) transparent borders, so a logo saved on a big empty canvas is shown at its real size
    static byte[] trimTransparent(byte[] png) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
            if (img == null || !img.getColorModel().hasAlpha()) {
                return png;
            }
            int minX = img.getWidth();
            int minY = img.getHeight();
            int maxX = -1;
            int maxY = -1;
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    if ((img.getRGB(x, y) >>> 24) > 16) {
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            if (maxX < 0) {
                return png;
            }
            BufferedImage cut = img.getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(cut, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            return png;
        }
    }
    private static String join(String sep, String... parts) {
        List<String> kept = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                kept.add(p.trim());
            }
        }
        return String.join(sep, kept);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    // VERY_GOOD -> Very good
    private static String nice(Object value) {
        if (value == null) {
            return "";
        }
        String s = value.toString().replace('_', ' ').toLowerCase(Locale.ROOT);
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // "amol janrao" -> "Amol Janrao"
    private static String titleCase(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (String word : name.trim().split("\\s+")) {
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    private static String mm(Object value) {
        return ((BigDecimal) value).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    // 65050 cents, USD -> "Six hundred fifty US dollars and fifty cents only"
    static String amountInWords(long minorUnits, String currency) {
        long whole = minorUnits / 100;
        long cents = minorUnits % 100;
        boolean one = whole == 1;
        String unit = "USD".equals(currency) ? (one ? "US dollar" : "US dollars")
                : "INR".equals(currency) ? (one ? "rupee" : "rupees") : currency;
        String sub = "INR".equals(currency) ? "paise" : "cents";
        String text = words(whole) + " " + unit;
        if (cents > 0) {
            text += " and " + words(cents) + " " + sub;
        }
        text += " only";
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static final String[] ONES = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight",
            "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen",
            "nineteen"};
    private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty",
            "ninety"};

    private static String words(long n) {
        if (n < 20) {
            return ONES[(int) n];
        }
        if (n < 100) {
            return TENS[(int) (n / 10)] + (n % 10 == 0 ? "" : "-" + ONES[(int) (n % 10)]);
        }
        if (n < 1000) {
            return ONES[(int) (n / 100)] + " hundred" + (n % 100 == 0 ? "" : " " + words(n % 100));
        }
        long[] scale = {1_000_000_000L, 1_000_000L, 1_000L};
        String[] names = {" billion", " million", " thousand"};
        for (int i = 0; i < scale.length; i++) {
            if (n >= scale[i]) {
                return words(n / scale[i]) + names[i] + (n % scale[i] == 0 ? "" : " " + words(n % scale[i]));
            }
        }
        return Long.toString(n);
    }
}