package com.threadtrace.importer;

import com.threadtrace.IntegrationSupport;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.threadtrace.demo.DemoDataService;
import com.threadtrace.lot.application.LotCommands.OutputSpec;
import com.threadtrace.lot.application.LotCommands.RecordEvent;
import com.threadtrace.lot.application.LotEventService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static com.threadtrace.IntegrationSupport.H2_OPTIONS;
import static com.threadtrace.IntegrationSupport.URL;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** FR9: valid rows are imported, invalid rows are rejected one by one with a reason, in CSV and in Excel. */
@SpringBootTest(properties = {URL + "import" + H2_OPTIONS})
@AutoConfigureMockMvc
class ImportTest {
    @DynamicPropertySource
    static void dirs(DynamicPropertyRegistry registry) {
        IntegrationSupport.freshDirs(registry, "import");
    }

    @Autowired MockMvc mvc;
    @Autowired DemoDataService demo;
    @Autowired LotEventService events;

    @BeforeEach
    void seed() {
        demo.load();
        for (String lot : List.of("FAB-IMP-1", "FAB-IMP-2")) {
            {
                try {
                    events.record(new RecordEvent("receive", null, null, null, "FABMILL-1", "NORDIC", null, null,
                            List.of(new OutputSpec(lot, null, "KG", 100.0, null, null, null,
                                    Map.of("composition", Map.of("cotton", 1.0)))), null, null, null, null), "test");
                } catch (RuntimeException alreadyThere) {
                    // the context is shared by the tests of this class
                }
            }
        }
    }

    @Test
    void csvImportAcceptsGoodRowsAndReportsRejectedRowsWithReasons() throws Exception {
        String csv = String.join("\n",
                "cut_date,facility,line,input_lot,input_kg,output_lot,output_pieces,output_kg,style",
                "2026-11-01,DHK-FAC,L1,FAB-IMP-1,50,CUT-IMP-1,100,45,NJ-100",
                "2026-11-01,DHK-FAC,L1,FAB-IMP-1,10,CUT-IMP-2,20,abc,NJ-100",
                "2026-11-01,DHK-FAC,L1,FAB-IMP-1,10,CUT-IMP-3,20,8,NJ-100",
                "2026-11-01,DHK-FAC,L1,NO-SUCH-LOT,10,CUT-IMP-4,20,8,NJ-100",
                "2026-11-01,DHK-FAC,L1,FAB-IMP-1,10,CUT-IMP-5,20,9,") + "\n";
        mvc.perform(multipart("/api/imports/cutting-report")
                        .file(new MockMultipartFile("file", "cut.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                        .with(httpBasic("factory", "factory123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(5))
                .andExpect(jsonPath("$.accepted").value(2))     // row 1 and row 3 (20% loss is FLAGGED, not blocked)
                .andExpect(jsonPath("$.rejected").value(3))
                .andExpect(content().string(containsString("output_kg is not a number")))
                .andExpect(content().string(containsString("UNKNOWN_LOT")))
                .andExpect(content().string(containsString("Missing value for style")));
        mvc.perform(get("/api/lots/CUT-IMP-1").with(httpBasic("auditor", "auditor123"))).andExpect(status().isOk());
        mvc.perform(get("/api/lots/CUT-IMP-2").with(httpBasic("auditor", "auditor123"))).andExpect(status().isNotFound());
    }

    @Test
    void excelImportGoesThroughTheSameRules() throws Exception {
        byte[] xlsx;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("cutting");
            String[] header = {"cut_date", "facility", "line", "input_lot", "input_kg", "output_lot", "output_pieces",
                    "output_kg", "style"};
            Row h = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                h.createCell(i).setCellValue(header[i]);
            }
            Row r = sheet.createRow(1);
            String[] text = {"2026-11-02", "DHK-FAC", "L1", "FAB-IMP-2", null, "CUT-IMP-X1", null, null, "NJ-100"};
            double[] num = {0, 0, 0, 0, 40, 0, 80, 36, 0};
            for (int i = 0; i < header.length; i++) {
                if (text[i] != null) {
                    r.createCell(i).setCellValue(text[i]);
                } else {
                    r.createCell(i).setCellValue(num[i]);
                }
            }
            wb.write(out);
            xlsx = out.toByteArray();
        }
        mvc.perform(multipart("/api/imports/cutting-report")
                        .file(new MockMultipartFile("file", "cut.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx))
                        .with(httpBasic("factory", "factory123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(1))
                .andExpect(jsonPath("$.rejected").value(0));
    }

    @Test
    void wrongColumnsAndWrongFormatAreRefusedUpFront() throws Exception {
        mvc.perform(multipart("/api/imports/cutting-report")
                        .file(new MockMultipartFile("file", "cut.csv", "text/csv", "a,b\n1,2\n".getBytes(StandardCharsets.UTF_8)))
                        .with(httpBasic("factory", "factory123")))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/imports/cutting-report")
                        .file(new MockMultipartFile("file", "cut.pdf", "application/pdf", new byte[]{1}))
                        .with(httpBasic("factory", "factory123")))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/imports/cutting-report")
                        .file(new MockMultipartFile("file", "cut.csv", "text/csv", "a\n".getBytes(StandardCharsets.UTF_8)))
                        .with(httpBasic("nordic", "nordic123")))
                .andExpect(status().isForbidden());
    }
}
