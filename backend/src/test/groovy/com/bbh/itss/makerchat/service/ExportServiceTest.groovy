package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.repository.EventRepository
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.persistence.EntityNotFoundException
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import spock.lang.Specification
import spock.lang.Unroll

import java.time.LocalDateTime

class ExportServiceTest extends Specification {

    def eventRepositoryMock = Mock(EventRepository)
    def objectMapper = new ObjectMapper()
    def json = objectMapper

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

    private void stored(String responseMessage) {
        eventRepositoryMock.findById(7L) >> Optional.of(new Event(eventId: 7L, responseMessage: responseMessage))
    }

    def "an answer of the data service is exported in the order of its columns"() {
        given:
        stored('{"dataTable":[{"trades":"412","currency_pair":"EURUSD"},{"currency_pair":"USDJPY"}],"columns":["currency_pair","trades"]}')

        when:
        def table = exportService.getExportDataForEvent(7L)

        then:
        table.headers == ["currency_pair", "trades"]
        table.rows == [["EURUSD", "412"], ["USDJPY", null]]
    }

    def "an answer of the data service without a column list uses the keys of the first row"() {
        given:
        stored('{"dataTable":[{"currency_pair":"EURUSD","trades":"412"}],"columns":null}')

        expect:
        exportService.getExportDataForEvent(7L).headers == ["currency_pair", "trades"]
    }

    @Unroll
    def "an event with #description cannot be exported"() {
        given:
        stored(responseMessage)

        when:
        exportService.getExportDataForEvent(7L)

        then:
        def failure = thrown(IllegalStateException)
        failure.message == reason

        where:
        description               | responseMessage                           | reason
        "no answer"               | null                                      | "No response message for event: 7"
        "a blank answer"          | "  "                                      | "No response message for event: 7"
        "an error message"        | "Error occurred during execution in KDB"  | "Failed to parse response message for event: 7"
        "an answer without rows"  | '{"error":"type mismatch"}'               | "Response message does not contain tabular data for event: 7"
        "an empty list of rows"   | "[]"                                      | "No data to export for event: 7"
    }

    def "an unknown event cannot be exported"() {
        given:
        eventRepositoryMock.findById(404L) >> Optional.empty()

        when:
        exportService.getExportDataForEvent(404L)

        then:
        def failure = thrown(EntityNotFoundException)
        failure.message == "Event not found: 404"
    }

    def "CSV values that contain separators, quotes, line breaks or outer spaces are quoted"() {
        given:
        stored(json.writeValueAsString([[plain: "EURUSD", comma: "1,284", quote: 'the "best" pair', semicolon: "a;b",
                                         lines: "first\nsecond", padded: " padded ", missing: null]]))

        when:
        def lines = new String(exportService.exportCsv(7L), "UTF-8").split("\r\n", -1)

        then:
        lines[0] == "plain,comma,quote,semicolon,lines,padded,missing"
        lines[1] == 'EURUSD,"1,284","the ""best"" pair","a;b","first\nsecond"," padded ",'
        lines[2] == ""
    }

    def "the workbook has a bold header row and typed cells for numbers, dates and text"() {
        given:
        stored(json.writeValueAsString([
                [pair: "EURUSD", volume: "1,284,500.75", traded_on: "2026-03-05", booked_at: "2026-03-05 14:07:09", note: null],
                [pair: "USDJPY", volume: "902300", traded_on: "2026-03-06", booked_at: "2026-03-06T08:00:00Z", note: "late booking"]]))

        when:
        def workbook = new XSSFWorkbook(new ByteArrayInputStream(exportService.generateWorkbook(7L)))
        def sheet = workbook.getSheet("Data")
        def firstRow = sheet.getRow(1)
        def secondRow = sheet.getRow(2)

        then:
        sheet.getRow(0).collect { it.stringCellValue } == ["pair", "volume", "traded_on", "booked_at", "note"]
        workbook.getFontAt(sheet.getRow(0).getCell(0).cellStyle.fontIndex).bold
        sheet.lastRowNum == 2

        and:
        firstRow.getCell(0).stringCellValue == "EURUSD"
        firstRow.getCell(1).cellType == CellType.NUMERIC
        firstRow.getCell(1).numericCellValue == 1284500.75d
        DateUtil.isCellDateFormatted(firstRow.getCell(2))
        firstRow.getCell(2).localDateTimeCellValue == LocalDateTime.of(2026, 3, 5, 0, 0)
        firstRow.getCell(3).localDateTimeCellValue == LocalDateTime.of(2026, 3, 5, 14, 7, 9)
        firstRow.getCell(4).cellType == CellType.BLANK

        and:
        secondRow.getCell(1).numericCellValue == 902300d
        DateUtil.isCellDateFormatted(secondRow.getCell(3))
        secondRow.getCell(4).stringCellValue == "late booking"

        cleanup:
        workbook?.close()
    }

    @Unroll
    def "the file name base '#requested' becomes '#safe'"() {
        expect:
        exportService.safeFileBase(requested) == safe

        where:
        requested                  | safe
        null                       | "export"
        "   "                      | "export"
        "fx volume+2026"           | "fxvolume2026"
        "../../etc/passwd"         | "etcpasswd"
        "report_2026-Q1"           | "report_2026-Q1"
        "???"                      | "export"
    }

    def "the download header carries the safe file name with a timestamp and the extension"() {
        expect:
        exportService.getContentDisposition("fx volume", ".csv") ==~
                /attachment; filename="fxvolume-\d{8}-\d{6}\.csv"; filename\*=UTF-8''fxvolume-\d{8}-\d{6}\.csv/
        exportService.timeStamp() ==~ /\d{8}-\d{6}/
    }
}
