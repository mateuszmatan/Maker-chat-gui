package com.bbh.itss.makerchat.controller

import com.bbh.itss.makerchat.service.ExportService
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import spock.lang.Specification
import spock.lang.Unroll

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class ExcelExportControllerSpec extends Specification {

    static final byte[] FILE = "currency_pair,trades\r\nEURUSD,412\r\n".bytes

    def exports = Mock(ExportService)
    def api = MockMvcBuilders.standaloneSetup(new ExcelExportController(exports)).build()

    @Unroll
    def "the #format export of an event is offered as a download named after the requested base"() {
        given:
        exports.exportCsv(71L) >> FILE
        exports.generateWorkbook(71L) >> FILE
        String disposition = "attachment; filename=\"fxvolume${extension}\""
        exports.getContentDisposition("fx volume", extension) >> disposition

        expect:
        api.perform(get("/api/export/${format}/71".toString()).param("filenameBase", "fx volume"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", contentType))
                .andExpect(header().string("Content-Disposition", disposition))
                .andExpect(content().bytes(FILE))

        where:
        format | extension | contentType
        "csv"  | ".csv"    | "text/csv"
        "xlsx" | ".xlsx"   | "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }

    def "the file is named export when no base is requested"() {
        given:
        exports.exportCsv(71L) >> FILE

        when:
        api.perform(get("/api/export/csv/71")).andExpect(status().isOk())

        then:
        1 * exports.getContentDisposition("export", ".csv") >> "attachment; filename=\"export.csv\""
    }
}
