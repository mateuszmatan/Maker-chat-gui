package com.bbh.itss.makerchat.controller.admin;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Access;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.EventDetails;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.EventRow;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PageResult;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.ServiceStatus;
import com.bbh.itss.makerchat.service.admin.AccessService;
import com.bbh.itss.makerchat.service.admin.EventLogService;
import com.bbh.itss.makerchat.service.admin.EventLogService.Filter;
import com.bbh.itss.makerchat.service.admin.ServiceStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "GPM view", description = "Event log (audit table) with the stage pipeline and the communication path of every request")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class GpmController {
    private final EventLogService events;
    private final AccessService accessService;
    private final ServiceStatusService services;

    @Operation(summary = "What the logged-in user may open: admin panel, GPM view")
    @GetMapping("/access")
    public Access access() {
        return accessService.current();
    }

    @Operation(summary = "Events, sortable and filterable (default: last 30 days, newest first)")
    @GetMapping("/gpm/events")
    public PageResult<EventRow> events(@RequestParam(required = false) String lanId,
                                       @RequestParam(required = false) String prompt,
                                       @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                                       @RequestParam(defaultValue = "false") boolean failedOnly,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "25") int size,
                                       @RequestParam(defaultValue = "requestTimestamp") String sort,
                                       @RequestParam(defaultValue = "true") boolean descending) {
        return events.search(new Filter(lanId, prompt, from, to, failedOnly), page, Math.min(Math.max(size, 1), 200),
                sort, descending);
    }

    @Operation(summary = "Stages and communication path of one event",
            description = "The stages (AIden GUI, AI Lab, data backend) with result, time spent and details, and every message"
                    + " between the business user, the GUI, AI Lab, the data service and its database in the order it travelled."
                    + " A step carries a time only where the audit log or the data service recorded one.")
    @GetMapping("/gpm/events/{eventId}")
    public EventDetails details(@PathVariable Long eventId) {
        return events.details(eventId);
    }

    @Operation(summary = "Status of the services the application calls and of the audit database, as in the admin panel")
    @GetMapping("/gpm/services")
    public List<ServiceStatus> services() {
        return services.current();
    }
}
