package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.repository.EventRepository
import com.fasterxml.jackson.databind.ObjectMapper
import spock.lang.Specification

class ExportServiceTest extends Specification {

    def eventRepositoryMock = Mock(EventRepository)
    def objectMapper = new ObjectMapper()

    ExportService exportService = new ExportService(eventRepositoryMock, objectMapper)

    def "getExportDataForEvent - should return correctly mapped ExportDataTable for event"() {
        given:
        def event = new Event();
        event.setEventId(1000)
        event.setResponseMessage('[{"PriceEffectiveDate":"2025-01-30","countOfDemand":"4","TargetSourceDescription":"BLUEBAY IG TS", "OriginalSourceDescription":"BLOOMBERG EVALUATIONS 4AM"}]');

        when:
        def result = exportService.getExportDataForEvent(1000L)

        then:
        1 * eventRepositoryMock.findById(1000L) >> Optional.of(event)
        result != null
        result.headers == ["PriceEffectiveDate", "countOfDemand", "TargetSourceDescription", "OriginalSourceDescription"]
        result.rows.size() == 1
        result.rows[0] == ["2025-01-30", "4", "BLUEBAY IG TS", "BLOOMBERG EVALUATIONS 4AM"]
    }

    def "exportCsv - should return valid CSV bytes with correct headers and values"() {
        given:
        def event = new Event()
        event.setResponseMessage('[{"PriceEffectiveDate":"2025-01-30","countOfDemand":"4","TargetSourceDescription":"BLUEBAY IG TS","OriginalSourceDescription":"BLOOMBERG EVALUATIONS 4AM"}]')

        when:
        def result = exportService.exportCsv(1000L)

        then:
        1 * eventRepositoryMock.findById(1000L) >> Optional.of(event)
        def csv = new String(result, "UTF-8")
        csv.contains("PriceEffectiveDate,countOfDemand,TargetSourceDescription,OriginalSourceDescription")
        csv.contains("2025-01-30,4,BLUEBAY IG TS,BLOOMBERG EVALUATIONS 4AM")
    }
}
