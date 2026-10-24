package io.pillopl.acceptance;

/**
 * The lever held by the test: moved with {@link #moveTo}, read by the router at every question.
 */
class InMemoryAcceptanceLever implements AcceptanceLever {

    private volatile Position position = new Position(Model.LEGACY, false);

    @Override
    public Position position() {
        return position;
    }

    void moveTo(Model answering, boolean comparing) {
        position = new Position(answering, comparing);
    }
}
