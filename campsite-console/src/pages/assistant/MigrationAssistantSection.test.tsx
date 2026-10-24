import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {
  ASSISTANT, MigrationAssistantSection, TEAM_STORAGE_KEY, type AssistantConfig, type AssistantSession, type PartyCard,
} from './MigrationAssistantSection';
import { adminUser, Fault, fakeBackend } from '../../test/backend';
import { renderWithProviders } from '../../test/render';

const config: AssistantConfig = {
  hasKey: true, model: 'anthropic/claude-opus-5.5', teamMode: true, dailyBudgetUsd: 3,
  migrationFolder: ['decyzje.json', 'problemy.json'], entries: 9, team: 'Zespół 1', spentUsd: 0.39,
};

const proposed: AssistantSession = {
  id: 's1', title: 'IT MOTORHOME FRIENDS na KAMP LAZISE', team: 'Zespół 1', model: 'anthropic/claude-opus-5.5', status: 'IDLE',
  events: [
    { id: 'e1', at: '2026-10-24T19:00:00Z', kind: 'user', text: 'Przenieś umowę IT MOTORHOME FRIENDS z KAMP LAZISE', data: {} },
    { id: 'e2', at: '2026-10-24T19:00:01Z', kind: 'tool', text: 'sql', data: { args: '{"query":"select 1"}' } },
    { id: 'e3', at: '2026-10-24T19:00:02Z', kind: 'tool-result', text: 'sql', data: { result: '{"wiersze":[[1]]}' } },
    { id: 'e4', at: '2026-10-24T19:00:03Z', kind: 'assistant', text: 'Przygotowałem propozycję.', data: {} },
  ],
  proposals: [{
    id: 'p1', title: 'Umowa z KAMP LAZISE', summary: 'D01, D02, D04', status: 'PROPOSED', at: '2026-10-24T19:00:02Z',
    preview: {
      gotowa: true, doWgrania: ['issuer("IT MOTORHOME FRIENDS")'], juzJest: [], problemy: [],
      podmioty: ['KAMP LAZISE', 'IT MOTORHOME FRIENDS'],
      polecenia: [{ polecenie: 'agreementWithCampsite("IT MOTORHOME FRIENDS", "KAMP LAZISE")', decyzja: 'D04', zrodlo: 'group_associatedgroup 600000733 -> 600000244' }],
      skutek: [{ pytanie: 'M1 karta 3000419707 na słupku IT-00559', legacy: true, partyPrzed: 'nie znam (pedestal IT-00559)', partyPo: true, przed: 'NIE ZNAM', po: 'ZGODNE' }],
    },
  }],
  noTransfer: [{ id: 'n1', at: '2026-10-24T19:00:05Z', title: 'Słupek bez grupy', decision: 'D13', reason: 'skasowane i bez grupy pomijamy' }],
  cannotMap: [{ id: 'c1', at: '2026-10-24T19:00:04Z', title: 'Umowa z sekcją', fact: 'umowa tylko z sekcją A', missing: 'P01 otwarty', toDecide: 'cały kemping albo nic' }],
  usage: { promptTokens: 1000, completionTokens: 100, costUsd: 0.39, teamSpentTodayUsd: 0.39, dailyBudgetUsd: 3 },
};

const kampLazise: PartyCard = {
  id: 'k1', nazwa: 'KAMP LAZISE', typ: 'ORGANIZATION_UNIT', role: ['ACCEPTOR'], identyfikatory: [], relacjiRazem: 1, slupki: ['IT-00559'],
  relacje: [{ id: 'r1', relacja: 'ACCEPTANCE_AGREEMENT', kierunek: 'od', drugaStrona: { id: 'i1', nazwa: 'IT MOTORHOME FRIENDS', role: ['ISSUER'] },
    od: '2026-10-24T19:00:05Z', do: null, obowiazuje: true }],
};

function backend(overrides: Record<string, unknown> = {}) {
  return fakeBackend({
    '/api/console/auth/currentUser': { user: adminUser },
    [`${ASSISTANT}/getConfig`]: { config },
    [`${ASSISTANT}/listSessions`]: { sessions: [{ id: 's1', title: proposed.title, status: 'IDLE', createdAt: '2026-10-24T19:00:00Z', proposals: 1, costUsd: 0.39 }] },
    [`${ASSISTANT}/getSession`]: { session: proposed },
    [`${ASSISTANT}/applyProposal`]: { session: { ...proposed, proposals: [{ ...proposed.proposals[0], status: 'APPLIED' }] } },
    [`${ASSISTANT}/getParty`]: { parties: [kampLazise] },
    ...overrides,
  });
}

describe('migration assistant', () => {
  beforeEach(() => localStorage.clear());

  it('sends the remembered team code with every call', async () => {
    localStorage.setItem(TEAM_STORAGE_KEY, 'abc123');
    const calls = backend();
    renderWithProviders(<MigrationAssistantSection />);

    expect(await screen.findByTestId('assistant-config')).toHaveTextContent('Zespół 1');
    expect(calls.callsTo(`${ASSISTANT}/getConfig`)[0].body).toEqual({ team: 'abc123' });
    expect(screen.getByTestId('assistant-team')).toHaveValue('abc123');
  });

  it('remembers a typed team code', async () => {
    backend();
    renderWithProviders(<MigrationAssistantSection />);

    await userEvent.type(screen.getByTestId('assistant-team'), 'zesp1');

    expect(localStorage.getItem(TEAM_STORAGE_KEY)).toBe('zesp1');
  });

  it('shows the refusal of the backend when a conversation cannot start', async () => {
    localStorage.setItem(TEAM_STORAGE_KEY, 'abc123');
    backend({ [`${ASSISTANT}/startSession`]: new Fault(409, 'CONFLICT', 'Zespół „Zespół 1” wykorzystał dzienny budżet asystenta') });
    renderWithProviders(<MigrationAssistantSection />);

    await userEvent.type(await screen.findByTestId('assistant-start-text'), 'Przenieś umowę');
    await userEvent.click(screen.getByTestId('assistant-start-send'));

    expect(await screen.findByTestId('assistant-error')).toHaveTextContent('wykorzystał dzienny budżet');
  });

  it('shows a proposal with its commands and effect, applies it and opens the party view', async () => {
    localStorage.setItem(TEAM_STORAGE_KEY, 'abc123');
    const calls = backend();
    renderWithProviders(<MigrationAssistantSection />);

    await userEvent.click(await screen.findByText(proposed.title));
    const proposal = await screen.findByTestId('assistant-proposal');
    expect(within(proposal).getByTestId('proposal-commands')).toHaveTextContent('D04');
    expect(within(proposal).getByTestId('proposal-effect')).toHaveTextContent('ZGODNE');
    expect(screen.getByTestId('assistant-cannot-map')).toHaveTextContent('P01 otwarty');
    expect(screen.getByTestId('assistant-no-transfer')).toHaveTextContent('Nie przenosimy (D13)');

    await userEvent.click(within(proposal).getByTestId('proposal-apply'));

    await waitFor(() => expect(calls.callsTo(`${ASSISTANT}/applyProposal`)).toHaveLength(1));
    expect(calls.callsTo(`${ASSISTANT}/applyProposal`)[0].body).toEqual({ team: 'abc123', sessionId: 's1', proposalId: 'p1' });
    const party = await screen.findByTestId('party-card');
    expect(party).toHaveTextContent('KAMP LAZISE');
    expect(party).toHaveTextContent('ACCEPTANCE_AGREEMENT');
    expect(party).toHaveTextContent('IT MOTORHOME FRIENDS');
  });
});
