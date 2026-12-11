package com.bbh.itss.makerchat.utils;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;

/* !!! FOR DEMO PURPOSE !!! */
@Component
public class PromptMock {

    @Value("${profile}")
    private String env;

    /* MOCKED examples PROMPT ---> Sparql query since Azure AI is not working yet */
    public final Map<String, String> examplePromptSparqlMapForRD = Map.of(
            // ------------------------ EXAMPLE PROMPT num. 1 ------------------------
            "What's the quantity of BLOOMBERG EVALUATIONS 4AM for every Target Source on 2025-01-30 ?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "SELECT ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription (COUNT(?SecurityAlias) AS ?countOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?record :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "          :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
                    "          :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "          :SecurityAlias ?SecurityAlias . \n" +
                    "  FILTER(?PriceEffectiveDate = \"2025-01-30\"^^xsd:date)\n" +
                    "  FILTER(?OriginalSourceDescription = \"BLOOMBERG EVALUATIONS 4AM\")\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 2 ------------------------
            "How much demand is there on 01/30/2025 for BLOOMBERG EVALUATIONS 4AM, show me the target source (TS) and the amount of demand for each?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
            "    PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
            "    SELECT ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription (COUNT(?SecurityAlias) AS ?countOfDemand)\n" +
            "    WHERE {\n" +
            "  ?record :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
            "          :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
            "          :TargetSourceDescription ?TargetSourceDescription ;\n" +
            "          :SecurityAlias ?SecurityAlias .\n" +
            "                FILTER(?PriceEffectiveDate = \"2025-01-30\"^^xsd:date)\n" +
            "        FILTER(?OriginalSourceDescription = \"BLOOMBERG EVALUATIONS 4AM\")\n" +
            "    }\n" +
            "    GROUP BY ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 3 ------------------------
            "What is the quantity of EUR for every Target Source on 01/30/2025?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate ?Currency ?TargetSourceDescription  (COUNT(?SecurityAlias) AS ?TotalQuantity)\n" +
                    "WHERE {\n" +
                    "    ?obs a :PricingObservation ;\n" +
                    "         :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "         :Currency ?Currency ;\n" +
                    "         :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "         :SecurityAlias ?SecurityAlias .\n" +
                    "            FILTER(?PriceEffectiveDate = \"2025-01-30\"^^xsd:date)\n" +
                    "    FILTER(?Currency = \"EUR\")\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?Currency ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 4 ------------------------
            "What's the quantity of exchange code BVMF for every Target Source on 01/30/2025?",
            "PREFIX :    <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate\n" +
                    "       ?TargetSourceDescription\n" +
                    "       ?PricingExchange\n" +
                    "       ?ExchangeName\n" +
                    "        (COUNT(?SecurityAlias) AS ?CountOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?obs a :PricingObservation ;\n" +
                    "       :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "       :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "       :SecurityAlias ?SecurityAlias ;\n" +
                    "       :PricingExchange ?PricingExchange ;\n" +
                    "       :hasSecurityMaster ?sec .\n" +
                    "            ?sec :ExchangeName ?ExchangeName .\n" +
                    "\n" +
                    "            FILTER ( ?PriceEffectiveDate = \"2025-01-30\"^^xsd:date )\n" +
                    "    FILTER ( ?PricingExchange = \"BVMF\" )\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?TargetSourceDescription ?PricingExchange ?ExchangeName",
            // ------------------------ EXAMPLE PROMPT num. 5 ------------------------
            "How much demand is there on 04/30/2025 for client BLUEBAY IG TS?  Show me the original source and the amount of demand for each?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "SELECT ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription (COUNT(?SecurityAlias) AS ?countOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?record :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "          :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
                    "          :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "          :SecurityAlias ?SecurityAlias .\n" +
                    "            FILTER(?PriceEffectiveDate = \"2025-04-30\"^^xsd:date)\n" +
                    "    FILTER(?TargetSourceDescription = \"BLUEBAY IG TS\")\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 6 ------------------------
            "What's the security quantity(demand) per each currency and Target Source on 05/05/2025?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate ?Currency ?TargetSourceDescription  (COUNT(?SecurityAlias) AS ?TotalQuantity)\n" +
                    "WHERE {\n" +
                    "    ?obs a :PricingObservation ;\n" +
                    "         :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "         :Currency ?Currency ;\n" +
                    "         :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "         :SecurityAlias ?SecurityAlias .\n" +
                    "            FILTER(?PriceEffectiveDate = \"2025-05-05\"^^xsd:date)\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?Currency ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 7 ------------------------
            "Please identify what TSs hold securities trading on exchange code XMEX on 04/16/2025 per currency, and in what quantity.",
            "PREFIX :    <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate\n" +
                    "       ?TargetSourceDescription\n" +
                    "       ?PricingExchange\n" +
                    "       ?ExchangeName\n" +
                    "       ?Currency\n" +
                    "        (COUNT(?SecurityAlias) AS ?CountOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?obs a :PricingObservation ;\n" +
                    "       :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "       :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "       :SecurityAlias ?SecurityAlias ;\n" +
                    "       :PricingExchange ?PricingExchange ;\n" +
                    "       :Currency ?Currency ;\n" +
                    "       :hasSecurityMaster ?sec .\n" +
                    "            ?sec :ExchangeName ?ExchangeName .\n" +
                    "\n" +
                    "            FILTER ( ?PriceEffectiveDate = \"2025-04-16\"^^xsd:date )\n" +
                    "    FILTER ( ?PricingExchange = \"XMEX\" )\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?TargetSourceDescription ?PricingExchange ?ExchangeName ?Currency",
            // ------------------------ EXAMPLE PROMPT num. 8 ------------------------
            "Give me all securities details that has local price change greater than 1% on 01/30/2025 for BLOOMBERG EVALUATIONS 4AM.",
            "PREFIX :   <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT DISTINCT\n" +
                    "    ?SecurityAlias\n" +
                    "    ?PriceEffectiveDate\n" +
                    "    ?OriginalSourceDescription\n" +
                    "    ?TargetSourceDescription\n" +
                    "    ?PriceChangePercent\n" +
                    "    ?ShortDescription\n" +
                    "    ?ExchangeName\n" +
                    "    ?InvestmentTypeDescription\n" +
                    "    ?ProcessingSecurityTypeDescription\n" +
                    "    ?CountryOfIssue\n" +
                    "    ?Currency\n" +
                    "WHERE {\n" +
                    "    # PricingObservation details\n" +
                    "    ?obs a :PricingObservation ;\n" +
                    "         :SecurityAlias ?SecurityAlias ;\n" +
                    "         :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "         :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
                    "         :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "         :PriceChangePercent ?PriceChangePercent ;\n" +
                    "         :Currency                   ?Currency ;\n" +
                    "         :hasSecurityMaster ?sec .\n" +
                    "    # SecurityMaster details\n" +
                    "    ?sec a :SecurityMaster ;\n" +
                    "         :ShortDescription ?ShortDescription ;\n" +
                    "         :ExchangeName     ?ExchangeName ;\n" +
                    "         :InvestmentTypeDescription         ?InvestmentTypeDescription ;\n" +
                    "         :ProcessingSecurityTypeDescription ?ProcessingSecurityTypeDescription ;\n" +
                    "         :CountryOfIssue                    ?CountryOfIssue .\n" +
                    "    # Filters\n" +
                    "    FILTER( ?PriceEffectiveDate = \"2025-01-30\"^^xsd:date )\n" +
                    "    FILTER( ?OriginalSourceDescription = \"BLOOMBERG EVALUATIONS 4AM\" )\n" +
                    "    FILTER( ?PriceChangePercent > 1 )  # PriceChangePercent is already in %\n" +
                    "}\n" +
                    "ORDER BY DESC(?PriceChangePercent)"

    );

    public final Map<String, String> examplePromptSparqlMapForQC = Map.of(
            // ------------------------ EXAMPLE PROMPT num. 1 ------------------------
            "What's the quantity of BLOOMBERG EVALUATIONS 4AM for every Target Source on 2024-01-30 ?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "SELECT ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription (COUNT(?SecurityAlias) AS ?countOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?record :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "          :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
                    "          :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "          :SecurityAlias ?SecurityAlias . \n" +
                    "  FILTER(?PriceEffectiveDate = \"2024-01-30\"^^xsd:date)\n" +
                    "  FILTER(?OriginalSourceDescription = \"BLOOMBERG EVALUATIONS 4AM\")\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 2 ------------------------
            "How much demand is there on 01/30/2024 for BLOOMBERG EVALUATIONS 4AM, show me the target source (TS) and the amount of demand for each?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "    PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "    SELECT ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription (COUNT(?SecurityAlias) AS ?countOfDemand)\n" +
                    "    WHERE {\n" +
                    "  ?record :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "          :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
                    "          :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "          :SecurityAlias ?SecurityAlias .\n" +
                    "                FILTER(?PriceEffectiveDate = \"2024-01-30\"^^xsd:date)\n" +
                    "        FILTER(?OriginalSourceDescription = \"BLOOMBERG EVALUATIONS 4AM\")\n" +
                    "    }\n" +
                    "    GROUP BY ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 3 ------------------------
            "What is the quantity of EUR for every Target Source on 01/30/2024?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate ?Currency ?TargetSourceDescription  (COUNT(?SecurityAlias) AS ?TotalQuantity)\n" +
                    "WHERE {\n" +
                    "    ?obs a :PricingObservation ;\n" +
                    "         :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "         :Currency ?Currency ;\n" +
                    "         :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "         :SecurityAlias ?SecurityAlias .\n" +
                    "            FILTER(?PriceEffectiveDate = \"2024-01-30\"^^xsd:date)\n" +
                    "    FILTER(?Currency = \"EUR\")\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?Currency ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 4 ------------------------
            "What's the quantity of exchange code XNMS for every Target Source on 01/30/2024?",
            "PREFIX :    <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate\n" +
                    "       ?TargetSourceDescription\n" +
                    "       ?PricingExchange\n" +
                    "       ?ExchangeName\n" +
                    "        (COUNT(?SecurityAlias) AS ?CountOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?obs a :PricingObservation ;\n" +
                    "       :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "       :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "       :SecurityAlias ?SecurityAlias ;\n" +
                    "       :PricingExchange ?PricingExchange ;\n" +
                    "       :hasSecurityMaster ?sec .\n" +
                    "            ?sec :ExchangeName ?ExchangeName .\n" +
                    "\n" +
                    "            FILTER ( ?PriceEffectiveDate = \"2024-01-30\"^^xsd:date )\n" +
                    "    FILTER ( ?PricingExchange = \"XNMS\" )\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?TargetSourceDescription ?PricingExchange ?ExchangeName",
            // ------------------------ EXAMPLE PROMPT num. 5 ------------------------
            "How much demand is there on 01/30/2024 for client BLUEBAY IG TS?  Show me the original source and the amount of demand for each?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "SELECT ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription (COUNT(?SecurityAlias) AS ?countOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?record :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "          :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
                    "          :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "          :SecurityAlias ?SecurityAlias .\n" +
                    "            FILTER(?PriceEffectiveDate = \"2024-01-30\"^^xsd:date)\n" +
                    "    FILTER(?TargetSourceDescription = \"BLUEBAY IG TS\")\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?OriginalSourceDescription ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 6 ------------------------
            "What's the security quantity(demand) per each currency and Target Source on 01/30/2024?",
            "PREFIX : <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate ?Currency ?TargetSourceDescription  (COUNT(?SecurityAlias) AS ?TotalQuantity)\n" +
                    "WHERE {\n" +
                    "    ?obs a :PricingObservation ;\n" +
                    "         :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "         :Currency ?Currency ;\n" +
                    "         :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "         :SecurityAlias ?SecurityAlias .\n" +
                    "            FILTER(?PriceEffectiveDate = \"2024-01-30\"^^xsd:date)\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?Currency ?TargetSourceDescription",
            // ------------------------ EXAMPLE PROMPT num. 7 ------------------------
            "Please identify what TSs hold securities trading on exchange code XNMS on 01/30/2024 per currency, and in what quantity.",
            "PREFIX :    <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT ?PriceEffectiveDate\n" +
                    "       ?TargetSourceDescription\n" +
                    "       ?PricingExchange\n" +
                    "       ?ExchangeName\n" +
                    "       ?Currency\n" +
                    "        (COUNT(?SecurityAlias) AS ?CountOfDemand)\n" +
                    "WHERE {\n" +
                    "  ?obs a :PricingObservation ;\n" +
                    "       :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "       :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "       :SecurityAlias ?SecurityAlias ;\n" +
                    "       :PricingExchange ?PricingExchange ;\n" +
                    "       :Currency ?Currency ;\n" +
                    "       :hasSecurityMaster ?sec .\n" +
                    "            ?sec :ExchangeName ?ExchangeName .\n" +
                    "\n" +
                    "            FILTER ( ?PriceEffectiveDate = \"2024-01-30\"^^xsd:date )\n" +
                    "    FILTER ( ?PricingExchange = \"XNMS\" )\n" +
                    "}\n" +
                    "GROUP BY ?PriceEffectiveDate ?TargetSourceDescription ?PricingExchange ?ExchangeName ?Currency",
            // ------------------------ EXAMPLE PROMPT num. 8 ------------------------
            "Give me all securities details that has local price change greater than 1% on 01/30/2024 for BLOOMBERG EVALUATIONS 4AM.",
            "PREFIX :   <http://www.bbh.com/MakerChat/FundAccounting#>\n" +
                    "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n" +
                    "\n" +
                    "SELECT DISTINCT\n" +
                    "    ?SecurityAlias\n" +
                    "    ?PriceEffectiveDate\n" +
                    "    ?OriginalSourceDescription\n" +
                    "    ?TargetSourceDescription\n" +
                    "    ?PriceChangePercent\n" +
                    "    ?ShortDescription\n" +
                    "    ?ExchangeName\n" +
                    "    ?InvestmentTypeDescription\n" +
                    "    ?ProcessingSecurityTypeDescription\n" +
                    "    ?CountryOfIssue\n" +
                    "    ?Currency\n" +
                    "WHERE {\n" +
                    "    # PricingObservation details\n" +
                    "    ?obs a :PricingObservation ;\n" +
                    "         :SecurityAlias ?SecurityAlias ;\n" +
                    "         :PriceEffectiveDate ?PriceEffectiveDate ;\n" +
                    "         :OriginalSourceDescription ?OriginalSourceDescription ;\n" +
                    "         :TargetSourceDescription ?TargetSourceDescription ;\n" +
                    "         :PriceChangePercent ?PriceChangePercent ;\n" +
                    "         :Currency                   ?Currency ;\n" +
                    "         :hasSecurityMaster ?sec .\n" +
                    "    # SecurityMaster details\n" +
                    "    ?sec a :SecurityMaster ;\n" +
                    "         :ShortDescription ?ShortDescription ;\n" +
                    "         :ExchangeName     ?ExchangeName ;\n" +
                    "         :InvestmentTypeDescription         ?InvestmentTypeDescription ;\n" +
                    "         :ProcessingSecurityTypeDescription ?ProcessingSecurityTypeDescription ;\n" +
                    "         :CountryOfIssue                    ?CountryOfIssue .\n" +
                    "    # Filters\n" +
                    "    FILTER( ?PriceEffectiveDate = \"2024-01-30\"^^xsd:date )\n" +
                    "    FILTER( ?OriginalSourceDescription = \"BLOOMBERG EVALUATIONS 4AM\" )\n" +
                    "    FILTER( ?PriceChangePercent > 1 )  # PriceChangePercent is already in %\n" +
                    "}\n" +
                    "ORDER BY DESC(?PriceChangePercent)"
    );


    public Map<String, String> getPromptsPerCurrentEnv() {
        if (env.equals("qc")) {
            return examplePromptSparqlMapForQC;
        } else {
            return examplePromptSparqlMapForRD;
        }
    }
}


