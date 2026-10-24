package io.pillopl.acceptance;

/**
 * Name of a card issuer as the network knows it, e.g. "CARAVAN CLUB".
 */
public record IssuerName(String value) {

    public IssuerName {
        if (value == null || value.isBlank()) {
            throw new InvalidIssuerName(value);
        }
        value = value.trim();
    }

    public static IssuerName of(String value) {
        return new IssuerName(value);
    }

    @Override
    public String toString() {
        return value;
    }

    public static class InvalidIssuerName extends RuntimeException {

        InvalidIssuerName(String value) {
            super("Issuer name is missing: '" + value + "'");
        }
    }
}
