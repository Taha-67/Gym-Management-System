package in.ironline.model;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

/** Immutable issuer and recipient details captured when a payment receipt is issued. */
public record ReceiptSnapshot(
        String gymName,
        String branch,
        String location,
        String gymPhone,
        String gymEmail,
        String taxId,
        String receiptFooter,
        byte[] logoBytes,
        String memberCode,
        String memberPhone,
        String memberEmail
) implements Serializable {
    private static final long serialVersionUID = 1L;

    public ReceiptSnapshot {
        gymName = clean(gymName);
        branch = clean(branch);
        location = clean(location);
        gymPhone = clean(gymPhone);
        gymEmail = clean(gymEmail);
        taxId = clean(taxId);
        receiptFooter = clean(receiptFooter);
        logoBytes = logoBytes == null || logoBytes.length == 0
                ? new byte[0]
                : Arrays.copyOf(logoBytes, logoBytes.length);
        memberCode = clean(memberCode);
        memberPhone = clean(memberPhone);
        memberEmail = clean(memberEmail);
    }

    public static ReceiptSnapshot capture(WorkspaceSettings settings, Member member, Membership term) {
        WorkspaceSettings effective = settings == null ? WorkspaceSettings.defaults(false) : settings;
        String code = member != null
                ? member.shortCode()
                : (term != null && term.memberId() != null
                ? "MBR-" + term.memberId().toString().substring(0, 8).toUpperCase(Locale.ROOT)
                : "");
        return new ReceiptSnapshot(
                effective.gymName(),
                effective.branch(),
                effective.location(),
                effective.gymPhone(),
                effective.gymEmail(),
                effective.taxId(),
                effective.receiptFooter(),
                effective.logo().bytes(),
                code,
                member == null ? "" : member.phone(),
                member == null ? "" : member.email()
        );
    }

    @Override
    public byte[] logoBytes() {
        return logoBytes.length == 0 ? new byte[0] : Arrays.copyOf(logoBytes, logoBytes.length);
    }

    public boolean hasLogo() {
        return logoBytes.length > 0;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof ReceiptSnapshot that
                && Objects.equals(gymName, that.gymName)
                && Objects.equals(branch, that.branch)
                && Objects.equals(location, that.location)
                && Objects.equals(gymPhone, that.gymPhone)
                && Objects.equals(gymEmail, that.gymEmail)
                && Objects.equals(taxId, that.taxId)
                && Objects.equals(receiptFooter, that.receiptFooter)
                && Arrays.equals(logoBytes, that.logoBytes)
                && Objects.equals(memberCode, that.memberCode)
                && Objects.equals(memberPhone, that.memberPhone)
                && Objects.equals(memberEmail, that.memberEmail));
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(gymName, branch, location, gymPhone, gymEmail,
                taxId, receiptFooter, memberCode, memberPhone, memberEmail);
        return 31 * result + Arrays.hashCode(logoBytes);
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }
}
