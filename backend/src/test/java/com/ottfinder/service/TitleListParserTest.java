package com.ottfinder.service;

import com.ottfinder.service.TitleListParser.ParsedLine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TitleListParserTest {

    private ParsedLine one(String line) {
        return TitleListParser.parse(line).get(0);
    }

    @Test
    void readsTitlesWithAndWithoutRatings() {
        var lines = TitleListParser.parse("Maamla Legal Hai    7.5\nSt. Denis Medical\t7.0\n\nVelma\n");
        assertThat(lines).extracting(ParsedLine::title)
                .containsExactly("Maamla Legal Hai", "St. Denis Medical", "Velma");
        assertThat(lines).extracting(ParsedLine::rating).containsExactly(7.5, 7.0, null);
    }

    @Test
    void numbersThatBelongToTheTitleAreKept() {
        assertThat(one("Apollo 13").title()).isEqualTo("Apollo 13");
        assertThat(one("2.0").title()).isEqualTo("2.0");
        assertThat(one("Robot 2.0").fullTitle()).isEqualTo("Robot 2.0");
    }

    @Test
    void readsBulletsYearsAndOtherRatingStyles() {
        assertThat(one("1. The Paper (2025) - 8/10")).satisfies(l -> {
            assertThat(l.title()).isEqualTo("The Paper");
            assertThat(l.year()).isEqualTo(2025);
            assertThat(l.rating()).isEqualTo(8.0);
        });
        assertThat(one("• Afsos (7.7)").title()).isEqualTo("Afsos");
    }

    @Test
    void matchingIgnoresCaseSpacingAndPunctuationOnly() {
        assertThat(TitleListParser.key("st denis  medical")).isEqualTo(TitleListParser.key("St. Denis Medical"));
        assertThat(TitleListParser.key("Black Dove")).isNotEqualTo(TitleListParser.key("Black Doves"));
        assertThat(TitleListParser.key("കല")).isNotEqualTo(TitleListParser.key("കാല"));
    }

    @Test
    void skipsHeadingsAndSentencesButKeepsNotedTitles() {
        var lines = TitleListParser.parse("""
                1. TV series
                Sorted roughly by rating, highest first.
                Series    IMDb
                The Office (US)    9.0
                The Odyssey    Upcoming
                The Kashmir?    —
                Everything Everywhere All at Once    7.7
                The ratings are especially subject to change. See Mickey 17, 2025 mo
                Velma
                Tholu Madan    Short/independent
                Indian films
                Movie    IMDb
                """);
        assertThat(lines).filteredOn(l -> !l.skipped()).extracting(ParsedLine::title).containsExactly(
                "The Office", "The Odyssey", "The Kashmir?", "Everything Everywhere All at Once", "Velma",
                "Tholu Madan");
        assertThat(lines).filteredOn(ParsedLine::skipped).hasSize(6);
    }
}
