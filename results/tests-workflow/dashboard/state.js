window.STATE = {
  "target": "setCampsiteDefaultTariff (POST /api/console/tariff/setCampsiteDefaultTariff)",
  "mode": "auto",
  "started_at": "2026-12-15T09:54:10.510Z",
  "finished_at": "2026-12-15T10:03:30.321Z",
  "status": "done",
  "updated_at": "2026-12-15T10:03:30.321Z",
  "steps": [
    {
      "id": "clients",
      "title": "Clients of the method",
      "by": "deterministic + LLM",
      "status": "done",
      "started_at": "2026-12-15T09:54:13.391Z",
      "finished_at": "2026-12-15T09:54:44.085Z",
      "note": "CodeGraph 3, reading 3"
    },
    {
      "id": "advisor",
      "title": "Advisor: questions, answers, effects",
      "by": "LLM (fresh context)",
      "status": "done",
      "started_at": "2026-12-15T09:54:44.118Z",
      "finished_at": "2026-12-15T09:57:20.074Z",
      "note": "10 questions: code 9, assumption 1; 5 effects"
    },
    {
      "id": "pick",
      "title": "Pick effects to test",
      "by": "you",
      "status": "done",
      "started_at": "2026-12-15T09:57:20.103Z",
      "finished_at": "2026-12-15T09:57:20.166Z",
      "note": null
    },
    {
      "id": "tests",
      "title": "Characterization tests",
      "by": "LLM (fresh context)",
      "status": "done",
      "started_at": "2026-12-15T09:57:20.193Z",
      "finished_at": "2026-12-15T10:02:22.772Z",
      "note": null
    },
    {
      "id": "gates",
      "title": "Gates",
      "by": "deterministic",
      "status": "done",
      "started_at": "2026-12-15T10:02:22.823Z",
      "finished_at": "2026-12-15T10:03:28.379Z",
      "note": "all green"
    }
  ],
  "codegraph": {
    "count": 2,
    "note": "2 production caller(s), 1 test(s)",
    "at": "2026-12-15T09:54:17.544Z"
  },
  "clients": [
    {
      "name": "TariffApi.setCampsiteDefaultTariff → TariffApiService.setCampsiteDefaultTariff",
      "where": "campsite-api/src/main/java/io/pillopl/api/TariffApi.java:63",
      "source": "codegraph",
      "how": "interface-impl (heuristic)",
      "kind": "production",
      "at": "2026-12-15T09:54:17.474Z"
    },
    {
      "name": "TariffApiService.setCampsiteDefaultTariff → TariffApplicabilityService.setCampsiteDefaultTariff",
      "where": "campsite-core/src/main/java/io/pillopl/pricing/TariffApiService.java:237",
      "source": "codegraph",
      "how": "call",
      "kind": "production",
      "at": "2026-12-15T09:54:17.497Z"
    },
    {
      "name": "TariffApplicabilityServiceIntegrationTest.campsiteDefaultIsSetAndRemoved → TariffApplicabilityService.setCampsiteDefaultTariff",
      "where": "campsite-core/src/test/java/io/pillopl/pricing/TariffApplicabilityServiceIntegrationTest.java:98",
      "source": "codegraph",
      "how": "call",
      "kind": "test",
      "at": "2026-12-15T09:54:17.520Z"
    },
    {
      "name": "TariffWebService.setCampsiteDefaultTariff (POST /api/console/tariff/setCampsiteDefaultTariff)",
      "where": "campsite-endpoints/src/main/java/io/pillopl/webservice/console/tariff/TariffWebService.java:117",
      "source": "reading",
      "how": "calls through generic getBean() in AbstractWebService; the graph can't resolve the bean type",
      "kind": "production",
      "at": "2026-12-15T09:54:23.992Z"
    },
    {
      "name": "TariffsPage (console screen, 'Campsite default tariff' action)",
      "where": "campsite-console/src/pages/TariffsPage.tsx:103",
      "source": "reading",
      "how": "frontend calls the URL as a string; not in the Java graph",
      "kind": "production",
      "at": "2026-12-15T09:54:26.891Z"
    },
    {
      "name": "TariffWebServiceIntegrationTest (HTTP endpoint test)",
      "where": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/tariff/TariffWebServiceIntegrationTest.java:195",
      "source": "reading",
      "how": "calls the endpoint by URL string through MockMvc",
      "kind": "test",
      "at": "2026-12-15T09:54:30.605Z"
    }
  ],
  "questions": [
    {
      "id": "q1",
      "q": "Is TariffWebService the only production entry into setCampsiteDefaultTariff, or do other callers also set a campsite default tariff?",
      "a": "Yes: in production only TariffWebService (console POST, used by TariffsPage.tsx) reaches it via TariffApiService; DefaultTariffService.setDefaultTariff is called directly only by tests.",
      "source": "code",
      "where": "campsite-core/src/main/java/io/pillopl/pricing/TariffApiService.java:237",
      "asked_at": "2026-12-15T09:54:59.445Z",
      "answered_at": "2026-12-15T09:55:05.002Z"
    },
    {
      "id": "q2",
      "q": "Is the web endpoint a thin delegate, so tests can go through TariffApi, or does the HTTP layer add observable behaviour such as status codes on refusal?",
      "a": "Thin delegate: it only wraps ids and the returned TariffDTO; refusals are API exceptions that AbstractWebService/FaultMapper turn into HTTP status (NOT_EXISTS, WRONG_REQUEST, NOT_AUTHORIZED), so the HTTP endpoint is the natural, client-faithful test level.",
      "source": "code",
      "where": "campsite-endpoints/src/main/java/io/pillopl/webservice/console/common/AbstractWebService.java:52",
      "asked_at": "2026-12-15T09:55:11.214Z",
      "answered_at": "2026-12-15T09:55:21.941Z"
    },
    {
      "id": "q3",
      "q": "Where, other than the write's own response, can someone see the campsite default tariff take effect - which socket/pedestal tariff resolution uses it?",
      "a": "TariffResolver step 3: a socket with no seasonal contract, socket or pedestal assignment, whose pedestal hangs anywhere under the group, resolves to the nearest group default (source CAMPSITE_DEFAULT); visible via POST findSocketTariff and simulatePrice, and used by start answer, QR payment, consumption and billing.",
      "source": "code",
      "where": "campsite-core/src/main/java/io/pillopl/pricing/TariffResolver.java:100",
      "asked_at": "2026-12-15T09:55:24.247Z",
      "answered_at": "2026-12-15T09:55:29.049Z"
    },
    {
      "id": "q4",
      "q": "When a subgroup (section) has no default of its own, does it inherit the parent campsite's default, and what does removing the subgroup's own default do?",
      "a": "Yes: the nearest DefaultTariff on the parent line wins, so a section without its own inherits the campsite's; removing (tariffId null) deletes only the group's own attribute and the parent's default applies again, which the endpoint returns as the default now in effect.",
      "source": "code",
      "where": "campsite-core/src/main/java/io/pillopl/group/attribute/DefaultTariffService.java:35",
      "asked_at": "2026-12-15T09:55:32.437Z",
      "answered_at": "2026-12-15T09:55:36.774Z"
    },
    {
      "id": "q5",
      "q": "Which requests are refused, with what visible answer, and does a refused request leave the campsite's previous default untouched?",
      "a": "Refused before any write: unknown group 404, non-SITE group 400, SITE group outside the caller's campsite scope 403, tariff of another market than the caller's 403 (unknown tariff 404), caller without TARIFF_EDIT 403; since all checks precede the write the old default stays in effect, but no existing test checks that.",
      "source": "code",
      "where": "campsite-core/src/main/java/io/pillopl/pricing/TariffApiService.java:225",
      "asked_at": "2026-12-15T09:55:39.315Z",
      "answered_at": "2026-12-15T09:55:45.688Z"
    },
    {
      "id": "q6",
      "q": "Does a campsite default override tariffs already assigned to a socket or pedestal, or a guest's seasonal contract tariff?",
      "a": "No: it is step 3, so seasonal contract, socket and pedestal assignments active at the time still win; it only changes sockets that would otherwise fall through to the market default, and it replaces the market default for them.",
      "source": "code",
      "where": "campsite-core/src/main/java/io/pillopl/pricing/TariffResolver.java:80",
      "asked_at": "2026-12-15T09:55:49.059Z",
      "answered_at": "2026-12-15T09:55:53.115Z"
    },
    {
      "id": "q7",
      "q": "Is the change time-scoped (from a start date) or immediate, and does it also re-price supplies already plugged in or billed?",
      "a": "Immediate and without history: the DefaultTariff attribute has no start date, so any pricing resolved afterwards, even for a past plug-in time, sees the new default; already-stored prices are not recalculated by this operation. Whether pricing past plug-ins with the new default is intended only the business can say.",
      "source": "code",
      "where": "campsite-core/src/main/java/io/pillopl/pricing/PricingService.java:57",
      "asked_at": "2026-12-15T09:55:56.455Z",
      "answered_at": "2026-12-15T09:56:02.434Z"
    },
    {
      "id": "q8",
      "q": "Is the DefaultTariffChangedEvent observable anywhere (pedestal display refresh, audit log, another module) so a test should look for its effect?",
      "a": "No: no queue is ever registered for DEFAULT_TARIFF_CHANGED, so EventService drops it with a debug log; it has no observable effect and tests should not assert on it.",
      "source": "code",
      "where": "campsite-core/src/main/java/io/pillopl/event/EventService.java:44",
      "asked_at": "2026-12-15T09:56:05.638Z",
      "answered_at": "2026-12-15T09:56:11.643Z"
    },
    {
      "id": "q9",
      "q": "What does the console operator see on the Tariffs screen after setting or removing a campsite default, and which role reads the resulting socket tariff?",
      "a": "A toast 'Campsite default tariff: <name>' (the effective default) and, since all /api/console/tariff/ queries are invalidated, the Assignment chain panel (findSocketTariff, needs PEDESTAL_VIEW so also reception) and the Price simulator show the new tariff for a socket of that campsite; the screen offers no removal (tariffId is always sent).",
      "source": "code",
      "where": "campsite-console/src/pages/TariffsPage.tsx:103",
      "asked_at": "2026-12-15T09:56:13.771Z",
      "answered_at": "2026-12-15T09:56:20.167Z"
    },
    {
      "id": "q10",
      "q": "Is it intended that a changed campsite default also prices supplies whose plug-in was before the change, and should a characterization test pin that?",
      "a": "Code has no start date for the default and no doc states intent; I assume the business cares about the tariff in effect now and for new supplies, so tests pin today's resolution only and leave pricing of past plug-ins unpinned.",
      "source": "assumption",
      "where": null,
      "asked_at": "2026-12-15T09:56:23.258Z",
      "answered_at": "2026-12-15T09:56:27.289Z"
    }
  ],
  "effects": [
    {
      "id": "e1",
      "text": "After the manager sets a campsite default, a socket of that campsite (or of its sections) with no socket, pedestal or seasonal-contract tariff is priced with that tariff instead of the market default",
      "where": "POST findSocketTariff (source CAMPSITE_DEFAULT, tariff name) / Assignment chain panel / simulatePrice",
      "who": "reception, campsite manager",
      "recommended": true,
      "picked": true,
      "at": "2026-12-15T09:56:29.938Z"
    },
    {
      "id": "e2",
      "text": "A manager who tries to set the default of a campsite outside their scope (or a non-campsite group, or an unknown one) is refused, and the sockets of that campsite keep resolving to the tariff they had before; twin: the same request on their own campsite succeeds",
      "where": "POST setCampsiteDefaultTariff (403/400/404) + POST findSocketTariff before/after",
      "who": "campsite manager; reception of the other campsite",
      "recommended": true,
      "picked": true,
      "at": "2026-12-15T09:56:32.433Z"
    },
    {
      "id": "e3",
      "text": "Removing a section's own default makes its sockets fall back to the parent campsite's default, or to the market default when no ancestor has one; the answer names the default now in effect (or none)",
      "where": "POST setCampsiteDefaultTariff response effectiveDefaultTariff + POST findSocketTariff",
      "who": "campsite manager, reception",
      "recommended": false,
      "picked": false,
      "at": "2026-12-15T09:56:34.797Z"
    },
    {
      "id": "e4",
      "text": "A socket or pedestal that already has its own assigned tariff keeps it after the campsite default changes; only sockets without an assignment switch",
      "where": "POST findSocketTariff (source SOCKET/PEDESTAL unchanged)",
      "who": "reception, campsite manager",
      "recommended": false,
      "picked": false,
      "at": "2026-12-15T09:56:36.896Z"
    },
    {
      "id": "e5",
      "text": "A tariff of another market than the manager's cannot be made a campsite default; the request is refused and the campsite's default stays as it was",
      "where": "POST setCampsiteDefaultTariff (403) + POST findSocketTariff",
      "who": "campsite manager",
      "recommended": false,
      "picked": false,
      "at": "2026-12-15T09:56:39.022Z"
    }
  ],
  "pick": {
    "ids": [
      "e1",
      "e2"
    ],
    "by": "auto",
    "note": "picked automatically: advisor recommendation",
    "at": "2026-12-15T09:57:20.134Z"
  },
  "tests": [
    {
      "file": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/characterization/campsitedefault/CampsitePricing.java",
      "layer": "port",
      "at": "2026-12-15T09:59:41.918Z"
    },
    {
      "file": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/characterization/campsitedefault/Decision.java",
      "layer": "port",
      "at": "2026-12-15T09:59:44.247Z"
    },
    {
      "file": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/characterization/campsitedefault/SocketPrice.java",
      "layer": "port",
      "at": "2026-12-15T09:59:48.000Z"
    },
    {
      "file": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/characterization/campsitedefault/CampsitePricingDsl.java",
      "layer": "dsl",
      "at": "2026-12-15T10:00:00.576Z"
    },
    {
      "file": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/characterization/campsitedefault/CampsiteDefaultTariffScenarioTest.java",
      "layer": "scenario",
      "at": "2026-12-15T10:00:24.888Z"
    },
    {
      "file": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/characterization/campsitedefault/legacy/OldSystemTest.java",
      "layer": "driver",
      "at": "2026-12-15T10:00:27.113Z"
    },
    {
      "file": "campsite-endpoints/src/test/java/io/pillopl/webservice/console/characterization/campsitedefault/legacy/LegacyCampsitePricing.java",
      "layer": "driver",
      "at": "2026-12-15T10:01:35.207Z"
    }
  ],
  "gates": [
    {
      "id": "vocab",
      "title": "Vocabulary: no old-model words",
      "status": "pass",
      "evidence": "vocab-check: 6 files, 54 forbidden words: clean",
      "at": "2026-12-15T10:02:22.964Z"
    },
    {
      "id": "tests",
      "title": "Tests green, count > 0",
      "status": "pass",
      "evidence": "Tests run: 4, Failures: 0, Errors: 0 (exit 0), 12 s",
      "at": "2026-12-15T10:02:34.857Z"
    },
    {
      "id": "break-once",
      "title": "Break once: red from assertion, green after restore",
      "status": "pass",
      "evidence": "e1: red-from-assertion → green-after-restore; e2: red-from-assertion → green-after-restore",
      "at": "2026-12-15T10:03:28.356Z"
    }
  ],
  "attempts": 1,
  "max_retries": 2,
  "log": [
    {
      "at": "2026-12-15T09:54:13.534Z",
      "msg": "codegraph init -y (no index yet)"
    },
    {
      "at": "2026-12-15T09:54:17.309Z",
      "msg": "codegraph index built in 4 s"
    },
    {
      "at": "2026-12-15T09:54:44.040Z",
      "msg": "DefaultTariffChangedEvent (DEFAULT_TARIFF_CHANGED) has no registered listener: event dropped"
    },
    {
      "at": "2026-12-15T09:58:13.182Z",
      "msg": "Vocabulary built: 35 forbidden + 20 structural words, 12 allowed (analiza/tests-workflow/forbidden-words.json)"
    },
    {
      "at": "2026-12-15T10:00:35.655Z",
      "msg": "Scenario, DSL and port written; vocab-check clean on 6 files; port stub NotDrivenYet in place"
    },
    {
      "at": "2026-12-15T10:00:57.277Z",
      "msg": "Scenario red on the stub: 4 tests, 4 errors UnsupportedOperationException (no driver yet)"
    },
    {
      "at": "2026-12-15T10:01:54.724Z",
      "msg": "Driver green on the old system: CampsiteDefaultTariffScenarioTest Tests run: 4, Failures: 0, Errors: 0"
    },
    {
      "at": "2026-12-15T10:02:06.630Z",
      "msg": "Vocab-check clean on scenario/DSL/port (6 files); driver has 55 hits, so the vocabulary bites"
    }
  ]
};
