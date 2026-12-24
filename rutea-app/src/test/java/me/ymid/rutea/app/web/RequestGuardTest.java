package me.ymid.rutea.app.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Rutea no pide clave: lo que la protege es que solo le habla quien la abrió en su propio equipo. */
@SpringBootTest(properties = {"rutea.bogota-graph=../no-existe/bogota.rgraph", "rutea.warm-up=false"})
@AutoConfigureMockMvc
class RequestGuardTest {

    @Autowired
    MockMvc mvc;

    @Test
    void anotherWebsiteCannotAskForAPlan() throws Exception {
        mvc.perform(get("/api/areas?localities=11,10").header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", Matchers.containsString("otro sitio")));
    }

    /** DNS rebinding: el sitio ajeno apunta su dominio a 127.0.0.1 y para el navegador ya es el mismo origen. */
    @Test
    void aForeignDomainPointingToThisMachineIsRejected() throws Exception {
        mvc.perform(put("http://malo.test/api/live/11/LMVNoche/clock").header("Sec-Fetch-Site", "same-origin")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"running\":true,\"speed\":60}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail", Matchers.containsString("malo.test")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8080", "http://127.0.0.1:8080", "http://[::1]:8080", "http://LOCALHOST"})
    void theMapAndTheTerminalStillGetIn(String base) throws Exception {
        mvc.perform(get(base + "/api/localities")).andExpect(status().isOk());
        mvc.perform(get(base + "/api/localities").header("Sec-Fetch-Site", "same-origin")).andExpect(status().isOk());
        mvc.perform(get(base + "/api/localities").header("Sec-Fetch-Site", "none")).andExpect(status().isOk());
    }

    @Test
    void everyResponseTellsTheBrowserWhatIsAllowed() throws Exception {
        mvc.perform(get("/api/localities"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Content-Security-Policy", Matchers.allOf(
                        Matchers.containsString("default-src 'none'"), Matchers.containsString("frame-ancestors 'none'"),
                        Matchers.not(Matchers.containsString("unsafe-eval")))));
    }
}
