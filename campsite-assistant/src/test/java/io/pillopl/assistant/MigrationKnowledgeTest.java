package io.pillopl.assistant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MigrationKnowledgeTest {

    private final MigrationKnowledge knowledge = new MigrationKnowledge();

    @Test
    void loadsTheWholeContextOfTheModelCalls() {
        assertThat(knowledge.newModel()).contains("campsite-party");
        assertThat(knowledge.places()).contains("M1").contains("M4");
        assertThat(knowledge.mapping()).startsWith("### Co i jak").doesNotContain("### Trzy ficzery");
        assertThat(knowledge.world()).contains("agreementWithCampsite");
        assertThat(knowledge.folder()).containsKeys("decyzje.json", "problemy.json");
    }

    @Test
    void knowsTheEntriesOfTheMigrationFolderWhicheverFileTheyAreIn() {
        assertThat(knowledge.entry("d06")).hasValueSatisfying(e -> assertThat(e.usableDecision()).isTrue());
        assertThat(knowledge.entry("P02")).hasValueSatisfying(e -> assertThat(e.usableDecision()).isFalse());
        assertThat(knowledge.search("RENTAL")).extracting(MigrationKnowledge.Entry::id).contains("D12");
    }

    @Test
    void rejectedAndReplacedDecisionsCannotBeCited() {
        assertThat(knowledge.entry("D05")).hasValueSatisfying(e -> assertThat(e.usableDecision()).isFalse());
        assertThat(knowledge.entry("D08")).hasValueSatisfying(e -> assertThat(e.usableDecision()).isFalse());
        assertThat(knowledge.folderForPrompt()).contains("D08 [NIE WOLNO POWOŁAĆ: odrzucona]")
                .contains("D05 [NIE WOLNO POWOŁAĆ: zastąpiona]").contains("D06 [WOLNO POWOŁAĆ]")
                .doesNotContain("\"zapytania\"");
    }

    @Test
    void putsTheFolderIntoThePrompt() {
        assertThat(AssistantPrompt.context(knowledge)).contains("D04").contains("P01").contains("raport-przeniesienia.json").contains("Nie wymyślasz decyzji");
    }
}
