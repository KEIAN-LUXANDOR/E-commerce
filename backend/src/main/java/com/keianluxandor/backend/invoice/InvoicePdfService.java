package com.keianluxandor.backend.invoice;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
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
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

// The invoice PDF for a paid order. The customer downloads their own; an admin can download any.
// Seller details come from settings (INVOICE_*), so they can change without a new release.
@Service
public class InvoicePdfService {

    public record InvoicePdf(String invoiceNumber, byte[] bytes) {
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Kolkata"));
    private static final Color LINE = new Color(0xDD, 0xDD, 0xDD);

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final InvoiceIssuer invoiceIssuer;
    private final JdbcTemplate jdbc;
    private final String sellerName;
    private final String sellerAddress;
    private final String gstin;
    private final String iec;
    private final String footerNote;

    public InvoicePdfService(OrderRepository orderRepository, UserRepository userRepository,
                             InvoiceIssuer invoiceIssuer, JdbcTemplate jdbc,
                             @Value("${app.invoice.seller-name:Keian Luxandor}") String sellerName,
                             @Value("${app.invoice.seller-address:}") String sellerAddress,
                             @Value("${app.invoice.gstin:}") String gstin,
                             @Value("${app.invoice.iec:}") String iec,
                             @Value("${app.invoice.footer-note:}") String footerNote) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.invoiceIssuer = invoiceIssuer;
        this.jdbc = jdbc;
        this.sellerName = sellerName;
        this.sellerAddress = sellerAddress;
        this.gstin = gstin;
        this.iec = iec;
        this.footerNote = footerNote;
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
        String invoiceNumber = issued.number();
        Instant issuedAt = issued.at();
        User customer = userRepository.findById(order.getUserId()).orElse(null);
        return new InvoicePdf(invoiceNumber, render(order, customer, invoiceNumber, issuedAt));
    }

    private byte[] render(CustomerOrder order, User customer, String invoiceNumber, Instant issuedAt) {
        Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
        Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
        Font normal = FontFactory.getFont(FontFactory.HELVETICA, 10);
        Font small = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);
        String currency = order.getCurrency();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 40, 40, 40, 40);
        PdfWriter.getInstance(doc, out);
        doc.open();

        // Seller and invoice details
        PdfPTable head = new PdfPTable(new float[] {3, 2});
        head.setWidthPercentage(100);
        PdfPCell seller = cell("", Element.ALIGN_LEFT);
        seller.addElement(new Paragraph(sellerName, title));
        if (!sellerAddress.isBlank()) {
            seller.addElement(new Paragraph(sellerAddress.replace("\\n", "\n"), normal));
        }
        if (!gstin.isBlank()) {
            seller.addElement(new Paragraph("GSTIN: " + gstin, normal));
        }
        if (!iec.isBlank()) {
            seller.addElement(new Paragraph("IEC: " + iec, normal));
        }
        head.addCell(seller);
        PdfPCell meta = cell("", Element.ALIGN_RIGHT);
        meta.addElement(right(new Paragraph("INVOICE", title)));
        meta.addElement(right(new Paragraph("Invoice no: " + invoiceNumber, bold)));
        meta.addElement(right(new Paragraph("Invoice date: " + DATE.format(issuedAt), normal)));
        meta.addElement(right(new Paragraph("Order no: " + order.getOrderNumber(), normal)));
        meta.addElement(right(new Paragraph("Order date: " + DATE.format(order.getCreatedAt()), normal)));
        head.addCell(meta);
        doc.add(head);
        doc.add(new Paragraph(" "));

        // Bill to / ship to
        ShippingAddress a = order.getShippingAddress();
        StringBuilder shipTo = new StringBuilder(a.fullName()).append('\n').append(a.line1());
        if (a.line2() != null && !a.line2().isBlank()) {
            shipTo.append('\n').append(a.line2());
        }
        shipTo.append('\n').append(a.city());
        if (a.state() != null && !a.state().isBlank()) {
            shipTo.append(", ").append(a.state());
        }
        if (a.pincode() != null && !a.pincode().isBlank()) {
            shipTo.append(' ').append(a.pincode());
        }
        shipTo.append('\n').append(Countries.name(a.country())).append("\nPhone: ").append(a.phone());
        PdfPTable parties = new PdfPTable(2);
        parties.setWidthPercentage(100);
        PdfPCell billTo = cell("", Element.ALIGN_LEFT);
        billTo.addElement(new Paragraph("Bill to", bold));
        billTo.addElement(new Paragraph((customer == null ? a.fullName() : customer.getFullName())
                + (customer == null ? "" : "\n" + customer.getEmail()), normal));
        parties.addCell(billTo);
        PdfPCell ship = cell("", Element.ALIGN_LEFT);
        ship.addElement(new Paragraph("Ship to", bold));
        ship.addElement(new Paragraph(shipTo.toString(), normal));
        parties.addCell(ship);
        doc.add(parties);
        doc.add(new Paragraph(" "));

        // Lines
        PdfPTable lines = new PdfPTable(new float[] {0.5f, 5, 2, 2});
        lines.setWidthPercentage(100);
        for (String h : new String[] {"#", "Description", "SKU", "Amount (" + currency + ")"}) {
            PdfPCell c = new PdfPCell(new Phrase(h, bold));
            c.setBackgroundColor(new Color(0xF4, 0xF4, 0xF4));
            c.setBorderColor(LINE);
            c.setPadding(6);
            lines.addCell(c);
        }
        for (OrderItem item : order.getItems()) {
            lines.addCell(bordered(String.valueOf(item.getLineNumber()), normal, Element.ALIGN_LEFT));
            lines.addCell(bordered(item.getProductName()
                    + (item.getDescription() == null || item.getDescription().isBlank() ? "" : "\n" + item.getDescription()),
                    normal, Element.ALIGN_LEFT));
            lines.addCell(bordered(item.getSku(), normal, Element.ALIGN_LEFT));
            lines.addCell(bordered(OrderEmailService.money(item.getPricePaise(), currency), normal, Element.ALIGN_RIGHT));
        }
        doc.add(lines);

        // Totals
        PdfPTable totals = new PdfPTable(new float[] {7.5f, 2});
        totals.setWidthPercentage(100);
        addTotal(totals, "Subtotal", order.getSubtotalPaise(), currency, normal);
        if (order.getDiscountPaise() > 0) {
            addTotal(totals, "Discount" + (order.getCouponCode() == null ? "" : " (" + order.getCouponCode() + ")"),
                    -order.getDiscountPaise(), currency, normal);
        }
        addTotal(totals, "Insured shipping", order.getShippingPaise(), currency, normal);
        if (order.getGstPaise() > 0) {
            addTotal(totals, "Tax", order.getGstPaise(), currency, normal);
        }
        addTotal(totals, "Total paid", order.getTotalPaise(), currency, bold);
        doc.add(totals);
        doc.add(new Paragraph(" "));

        if (!footerNote.isBlank()) {
            doc.add(new Paragraph(footerNote.replace("\\n", "\n"), small));
        }
        doc.add(new Paragraph("Each diamond is shipped with its original grading certificate (GIA for natural, "
                + "IGI for lab-grown). Import duties and taxes in the destination country, if any, are payable "
                + "by the buyer unless stated otherwise.", small));
        doc.add(new Paragraph("This is a computer-generated invoice and needs no signature.", small));
        doc.close();
        return out.toByteArray();
    }

    private static void addTotal(PdfPTable table, String label, long amount, String currency, Font font) {
        String text = amount < 0 ? "- " + OrderEmailService.money(-amount, currency) : OrderEmailService.money(amount, currency);
        table.addCell(plain(label, font, Element.ALIGN_RIGHT));
        table.addCell(plain(text, font, Element.ALIGN_RIGHT));
    }

    private static PdfPCell cell(String text, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text));
        c.setBorder(PdfPCell.NO_BORDER);
        c.setHorizontalAlignment(align);
        return c;
    }

    private static PdfPCell plain(String text, Font font, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBorder(PdfPCell.NO_BORDER);
        c.setHorizontalAlignment(align);
        c.setPadding(4);
        return c;
    }

    private static PdfPCell bordered(String text, Font font, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, font));
        c.setBorderColor(LINE);
        c.setHorizontalAlignment(align);
        c.setPadding(6);
        return c;
    }

    private static Paragraph right(Paragraph p) {
        p.setAlignment(Element.ALIGN_RIGHT);
        return p;
    }
}
