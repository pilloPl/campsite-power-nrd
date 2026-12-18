package io.pillopl.webservice.console.characterization.defaulttariffspec.legacy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pillopl.dto.pricing.PriceComponentDTO;
import io.pillopl.dto.pricing.TariffDTO;
import io.pillopl.dto.pricing.TariffElementDTO;
import io.pillopl.group.Group;
import io.pillopl.group.GroupManager;
import io.pillopl.group.GroupType;
import io.pillopl.infrastructure.InfrastructureFixture;
import io.pillopl.infrastructure.Pedestal;
import io.pillopl.user.UserroleName;
import io.pillopl.webservice.console.ConsoleFixture;
import io.pillopl.webservice.console.characterization.defaulttariffspec.CampsitePricing;
import io.pillopl.webservice.console.characterization.defaulttariffspec.Decision;
import io.pillopl.webservice.console.characterization.defaulttariffspec.Decision.Refusal;
import io.pillopl.webservice.console.characterization.defaulttariffspec.SocketPrice;
import io.pillopl.webservice.console.characterization.defaulttariffspec.SocketPrice.PricedBy;
import io.pillopl.webservice.console.common.WebServicePaths;
import io.pillopl.webservice.console.tariff.ApplyTariffToPedestalsRequest;
import io.pillopl.webservice.console.tariff.FindSocketTariffRequest;
import io.pillopl.webservice.console.tariff.SaveTariffRequest;
import io.pillopl.webservice.console.tariff.SetCampsiteDefaultTariffRequest;
import io.pillopl.webservice.console.tariff.SetMarketDefaultTariffRequest;
import io.pillopl.webservice.console.tariff.SimulatePriceRequest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Driver of the old console: campsites and sections are SITE groups under "HR SITES" (created with the
 * GroupManager, there is no console endpoint for it), pedestals come from the InfrastructureFixture, people are
 * Userinfo rows with a role and a scope group; tariffs, the market default, pedestal assignments, the campsite
 * default (setCampsiteDefaultTariff), findSocketTariff and simulatePrice go through the HTTP endpoints.
 * No assertions here: HTTP statuses become refusal reasons.
 */
public class LegacyCampsitePricing implements CampsitePricing {

    private static final String PATH = WebServicePaths.TARIFF;
    private static final String ADMIN = "wf.market.admin";

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final ConsoleFixture console;
    private final GroupManager groupManager;
    private final InfrastructureFixture infrastructure;

    private final Map<String, Group> groups = new HashMap<>();
    private final Map<String, Long> tariffIds = new HashMap<>();
    private final Map<String, Long> socketIds = new HashMap<>();
    private boolean adminHired;

    public LegacyCampsitePricing(MockMvc mockMvc, ObjectMapper objectMapper, ConsoleFixture console,
                                 GroupManager groupManager, InfrastructureFixture infrastructure) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.console = console;
        this.groupManager = groupManager;
        this.infrastructure = infrastructure;
    }

    @Override
    public void openCampsite(String campsite) {
        groups.put(campsite, groupManager.createChildGroup(console.site("HR SITES"), campsite, campsite,
                GroupType.SITE));
    }

    @Override
    public void openSection(String campsite, String section) {
        groups.put(section, groupManager.createChildGroup(groups.get(campsite), section, section, GroupType.SITE));
    }

    @Override
    public void installPedestal(String pedestalCode, String campsiteOrSection) {
        Pedestal pedestal = infrastructure.pedestal(pedestalCode, groups.get(campsiteOrSection), 1);
        socketIds.put(pedestalCode, pedestal.getSockets().get(0).getId());
    }

    @Override
    public void hireManager(String person, String campsite) {
        console.user(username(person), UserroleName.CAMPSITE_MANAGER, console.staff("HR RECEPTION"),
                console.staff("HR RECEPTION"), groups.get(campsite));
    }

    @Override
    public void hireReception(String person, String campsite) {
        console.user(username(person), UserroleName.RECEPTION, console.staff("HR RECEPTION"),
                console.staff("HR RECEPTION"), groups.get(campsite));
    }

    @Override
    public Decision publishTariff(String tariff, BigDecimal pricePerKwh) {
        TariffDTO dto = new TariffDTO(null, tariff, tariff + " per kWh", null, null, false, null, null, List.of(
                new TariffElementDTO(null, 0, List.of(new PriceComponentDTO(null, "ENERGY", pricePerKwh, 1, null)),
                        null)));
        MockHttpServletResponse response = call(admin(), "/saveTariff", new SaveTariffRequest(dto));
        if (response.getStatus() == 200) {
            tariffIds.put(tariff, json(response).path("tariff").path("id").asLong());
        }
        return decision(response, Refusal.WRONG_REQUEST);
    }

    @Override
    public Decision makeMarketStandard(String tariff) {
        return decision(call(admin(), "/setMarketDefaultTariff", new SetMarketDefaultTariffRequest(
                tariffIds.get(tariff))), Refusal.WRONG_REQUEST);
    }

    @Override
    public Decision pricePedestalWith(String person, String pedestalCode, String tariff) {
        return decision(call(username(person), "/applyTariffToPedestals", new ApplyTariffToPedestalsRequest(
                List.of(pedestalCode), tariffIds.get(tariff), LocalDateTime.now().minusDays(1))),
                Refusal.WRONG_REQUEST);
    }

    @Override
    public Decision setCampsiteDefault(String person, String campsiteOrSection, String tariff) {
        Group group = groups.get(campsiteOrSection);
        return decision(call(username(person), "/setCampsiteDefaultTariff", new SetCampsiteDefaultTariffRequest(
                group != null ? group.getId() : -1L, tariffIds.get(tariff))), Refusal.NOT_A_CAMPSITE);
    }

    @Override
    public SocketPrice priceOfSocket(String person, String pedestalCode) {
        MockHttpServletResponse response = call(username(person), "/findSocketTariff",
                new FindSocketTariffRequest(socketIds.get(pedestalCode), null));
        if (response.getStatus() != 200) {
            throw new IllegalStateException("findSocketTariff answered " + response.getStatus());
        }
        JsonNode socketTariff = json(response).path("socketTariff");
        String source = socketTariff.path("source").asText(null);
        if (source == null) {
            return new SocketPrice(null, PricedBy.NO_TARIFF);
        }
        return new SocketPrice(socketTariff.path("tariff").path("name").asText(null), PricedBy.valueOf(source));
    }

    @Override
    public BigDecimal costOfSupply(String person, String pedestalCode, BigDecimal kwh) {
        LocalDateTime plugIn = LocalDateTime.now().minusHours(2);
        MockHttpServletResponse response = call(username(person), "/simulatePrice", new SimulatePriceRequest(
                socketIds.get(pedestalCode), null, plugIn, plugIn.plusHours(1), kwh, null));
        if (response.getStatus() != 200) {
            throw new IllegalStateException("simulatePrice answered " + response.getStatus());
        }
        JsonNode cost = json(response).path("simulation").path("cost");
        return cost.isMissingNode() || cost.isNull() ? null : cost.decimalValue();
    }

    private String admin() {
        if (!adminHired) {
            console.hrAdmin(ADMIN);
            adminHired = true;
        }
        return ADMIN;
    }

    private static String username(String person) {
        return "wf." + person.toLowerCase().replace(' ', '.');
    }

    private static Decision decision(MockHttpServletResponse response, Refusal onBadRequest) {
        return switch (response.getStatus()) {
            case 200 -> Decision.accepted();
            case 400 -> Decision.refused(onBadRequest);
            case 403 -> Decision.refused(Refusal.NOT_ALLOWED);
            case 404 -> Decision.refused(Refusal.NOT_FOUND);
            case 409 -> Decision.refused(Refusal.CONFLICT);
            default -> Decision.refused(Refusal.OTHER);
        };
    }

    private MockHttpServletResponse call(String caller, String operation, Object request) {
        try {
            return mockMvc.perform(post(PATH + operation).with(user(caller)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(request))).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(operation + " failed", e);
        }
    }

    private JsonNode json(MockHttpServletResponse response) {
        try {
            return objectMapper.readTree(response.getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException("unreadable answer", e);
        }
    }
}
