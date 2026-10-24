import {
  Accordion, AccordionDetails, AccordionSummary, Alert, Box, Button, Chip, CircularProgress, Divider, List,
  ListItemButton, ListItemText, Paper, Stack, TextField, Typography,
} from '@mui/material';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { errorMessage, post } from '../../api/client';
import { Section } from '../../components/Page';

/** Operations of the migration assistant; not in the generated schema (src/api/schema.d.ts is not regenerated for them). */
export const ASSISTANT = '/api/console/migrationAssistant';
export const TEAM_STORAGE_KEY = 'campsite.migrationAssistant.team';

type Json = Record<string, unknown>;

export interface AssistantConfig {
  engine?: string; hasKey: boolean; model: string; teamMode: boolean; dailyBudgetUsd: number; migrationFolder: string[];
  entries: number; team?: string; spentUsd?: number; teamError?: string;
}
export interface SessionRow { id: string; title: string; status: string; createdAt: string; proposals: number; costUsd: number }
export interface AssistantEvent { id: string; at: string; kind: string; text: string; data: Json }
export interface Answer {
  pytanie: string; legacy: unknown; partyPrzed: unknown; partyPo: unknown; przed: string; po: string; roznicaPo?: Json;
}
export interface Proposal {
  id: string; title: string; summary?: string; status: 'PROPOSED' | 'APPLIED' | 'REJECTED'; at: string;
  preview: {
    gotowa: boolean; doWgrania: string[]; juzJest: string[]; problemy: string[]; podmioty: string[];
    polecenia: { polecenie: string; decyzja: string; zrodlo: string }[]; skutek: Answer[];
  };
  result?: unknown;
}
export interface CannotMap { id: string; at: string; title: string; fact: string; source?: string; missing: string; toDecide: string }
export interface NoTransfer { id: string; at: string; title: string; decision: string; source?: string; reason: string }
export interface AssistantSession {
  id: string; title: string; team: string; model: string; status: 'IDLE' | 'RUNNING' | 'ERROR'; error?: string;
  events: AssistantEvent[]; proposals: Proposal[]; cannotMap: CannotMap[]; noTransfer?: NoTransfer[];
  usage: { promptTokens: number; completionTokens: number; costUsd: number; teamSpentTodayUsd: number; dailyBudgetUsd: number };
}
export interface PartyCard {
  id: string; nazwa: string; typ: string; role: string[]; identyfikatory: { typ: string; wartosc: string }[];
  relacje: { id: string; relacja: string; kierunek: 'do' | 'od'; drugaStrona: { id: string; nazwa?: string; role?: string[] };
    od: string; do: string | null; obowiazuje: boolean }[];
  relacjiRazem: number; slupki?: string[];
}

async function call<T>(operation: string, body: Json): Promise<T> {
  const untyped = post as unknown as (path: string, body: unknown) => Promise<T>;
  return untyped(`${ASSISTANT}/${operation}`, body);
}

function readTeam(): string {
  try {
    const fromLink = new URLSearchParams(window.location.search).get('zespol');
    if (fromLink) {
      localStorage.setItem(TEAM_STORAGE_KEY, fromLink);
      return fromLink;
    }
    return localStorage.getItem(TEAM_STORAGE_KEY) ?? '';
  } catch {
    return '';
  }
}

function rememberTeam(team: string) {
  try { localStorage.setItem(TEAM_STORAGE_KEY, team); } catch { /* private window: the field still works */ }
}

function shown(value: unknown): string {
  if (value === undefined || value === null) return '';
  if (typeof value === 'string') return value;
  if (Array.isArray(value)) return value.length === 0 ? '—' : value.map(shown).join(', ');
  const many = value as { liczba?: number; pierwsze?: unknown[] };
  if (typeof many === 'object' && many.liczba !== undefined && Array.isArray(many.pierwsze)) {
    return `${many.liczba}: ${many.pierwsze.map(shown).join(', ')}, …`;
  }
  return JSON.stringify(value);
}

/** The model writes light Markdown; only **bold** is rendered, the rest stays as text. */
function Rich({ text }: { text: string }) {
  return <>{text.split(/(\*\*[^*]+\*\*)/g).map((part, i) => (part.startsWith('**') && part.endsWith('**') && part.length > 4
    ? <b key={i}>{part.slice(2, -2)}</b> : <span key={i}>{part}</span>))}</>;
}
const usd = (value?: number) => `$${(value ?? 0).toFixed(3)}`;
const VERDICT_COLOR: Record<string, 'success' | 'error' | 'warning' | 'default'> = { ZGODNE: 'success', 'RÓŻNE': 'error', 'NIE ZNAM': 'warning' };

/**
 * „Asystent migracji”: a conversation with the model that moves legacy group data into the Party model. The model
 * checks the pasted case in the database, looks for a decision in the migration folder and proposes world commands
 * with the answers of M1–M4 before and after; a person applies (Wgraj) or rejects (Odrzuć). „Widok Party” shows what
 * the new model knows about a party. Every call carries the team code (remembered in this browser).
 */
export function MigrationAssistantSection() {
  const [team, setTeam] = useState(readTeam);
  const [sessionId, setSessionId] = useState<string | null>(null);
  const [partyQuery, setPartyQuery] = useState<string | null>(null);
  const client = useQueryClient();

  const config = useQuery<AssistantConfig, Error>({
    queryKey: [ASSISTANT, 'config', team],
    queryFn: async () => (await call<{ config: AssistantConfig }>('getConfig', { team })).config,
  });
  const sessions = useQuery<SessionRow[], Error>({
    queryKey: [ASSISTANT, 'sessions', team],
    queryFn: async () => (await call<{ sessions: SessionRow[] }>('listSessions', { team })).sessions,
    enabled: !config.data?.teamError && (!!team || config.data?.teamMode === false),
    refetchInterval: 10_000,
  });
  const refresh = () => client.invalidateQueries({ predicate: (q) => q.queryKey[0] === ASSISTANT });
  const start = useMutation<AssistantSession, Error, string>({
    mutationFn: async (message) => (await call<{ session: AssistantSession }>('startSession', { team, message })).session,
    onSuccess: (session) => { setSessionId(session.id); void refresh(); },
  });

  return (
    <Section title="Asystent migracji" testId="migration-assistant">
      <Stack spacing={2}>
        <Stack direction="row" spacing={2} alignItems="center" flexWrap="wrap" useFlexGap>
          <TextField
            size="small" label="Kod zespołu" value={team} sx={{ width: 220 }}
            onChange={(e) => { setTeam(e.target.value.trim()); rememberTeam(e.target.value.trim()); setSessionId(null); }}
            inputProps={{ 'data-testid': 'assistant-team' }}
          />
          {config.data && (
            <Typography variant="body2" color="text.secondary" data-testid="assistant-config">
              Model: {config.data.model || '—'}{config.data.engine === 'claude-code' ? ' (silnik lokalny claude-code, tylko testy prowadzącego)' : ''} · {config.data.team ? `${config.data.team}: ` : ''}
              wydane dziś {usd(config.data.spentUsd)} z {usd(config.data.dailyBudgetUsd)} · folder migracji:{' '}
              {config.data.migrationFolder.join(', ')} ({config.data.entries} wpisów)
            </Typography>
          )}
        </Stack>
        {config.error && <Alert severity="error">{errorMessage(config.error)}</Alert>}
        {config.data && !config.data.hasKey && <Alert severity="warning">Brak klucza OpenRouter: aplikacja musi mieć zmienną OPENROUTER_API_KEY (albo ASSISTANT_ENGINE=claude-code do testów lokalnych).</Alert>}
        {config.data?.teamError && <Alert severity="warning" data-testid="assistant-team-error">{config.data.teamError}</Alert>}

        <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems="flex-start">
          <Paper variant="outlined" sx={{ width: { xs: '100%', md: 240 }, flexShrink: 0 }}>
            <Stack direction="row" alignItems="center" sx={{ px: 1.5, py: 1 }}>
              <Typography variant="subtitle2" sx={{ flexGrow: 1 }}>Rozmowy</Typography>
              <Button size="small" onClick={() => setSessionId(null)}>Nowa</Button>
            </Stack>
            <Divider />
            <List dense disablePadding data-testid="assistant-sessions">
              {(sessions.data ?? []).length === 0 && <Typography variant="caption" color="text.secondary" sx={{ p: 1.5, display: 'block' }}>Brak rozmów</Typography>}
              {(sessions.data ?? []).map((s) => (
                <ListItemButton key={s.id} selected={s.id === sessionId} onClick={() => setSessionId(s.id)}>
                  <ListItemText primary={s.title} secondary={`${s.status === 'RUNNING' ? 'pracuje… · ' : ''}${s.proposals} propozycji · ${usd(s.costUsd)}`}
                    primaryTypographyProps={{ noWrap: true, fontSize: 13 }} />
                </ListItemButton>
              ))}
            </List>
          </Paper>

          <Box sx={{ flexGrow: 1, minWidth: 0, width: '100%' }}>
            {sessionId
              ? <Conversation team={team} id={sessionId} onParty={setPartyQuery} />
              : (
                <Paper variant="outlined" sx={{ p: 2 }}>
                  <Typography variant="subtitle2" gutterBottom>Nowa rozmowa</Typography>
                  <Typography variant="body2" color="text.secondary" gutterBottom>
                    Wklej przypadek z legacy (wiersze, identyfikatory, opis układu). Asystent sprawdzi go w bazie, poszuka decyzji
                    w folderze migracji i zaproponuje przeniesienie do modelu Party albo powie, czego nie umie zmapować. Wgrywasz Ty.
                  </Typography>
                  <Composer loading={start.isPending} disabled={!config.data?.hasKey || !!config.data?.teamError}
                    onSend={(text) => start.mutate(text)} testId="assistant-start" />
                  {start.error && <Alert severity="error" sx={{ mt: 1 }} data-testid="assistant-error">{errorMessage(start.error)}</Alert>}
                </Paper>
              )}
          </Box>
        </Stack>

        <PartyPanel query={partyQuery} onQuery={setPartyQuery} />
      </Stack>
    </Section>
  );
}

function Composer({ onSend, loading, disabled, testId }: { onSend: (text: string) => void; loading?: boolean; disabled?: boolean; testId: string }) {
  const [text, setText] = useState('');
  const send = () => { if (text.trim()) { onSend(text.trim()); setText(''); } };
  return (
    <Stack spacing={1}>
      <TextField
        multiline minRows={3} fullWidth size="small" value={text} placeholder="Np. wydawca X ma umowę z kempingiem Y (group_associatedgroup …). Przenieś."
        onChange={(e) => setText(e.target.value)} inputProps={{ 'data-testid': `${testId}-text` }}
        onKeyDown={(e) => { if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) send(); }}
      />
      <Box>
        <Button variant="contained" size="small" onClick={send} disabled={disabled || loading || !text.trim()} data-testid={`${testId}-send`}>
          {loading ? <CircularProgress size={16} /> : 'Wyślij'}
        </Button>
      </Box>
    </Stack>
  );
}

function Conversation({ team, id, onParty }: { team: string; id: string; onParty: (name: string) => void }) {
  const client = useQueryClient();
  const session = useQuery<AssistantSession, Error>({
    queryKey: [ASSISTANT, 'session', team, id],
    queryFn: async () => (await call<{ session: AssistantSession }>('getSession', { team, sessionId: id })).session,
    refetchInterval: (q) => (q.state.data?.status === 'RUNNING' ? 1500 : false),
  });
  const update = (s: AssistantSession) => {
    client.setQueryData([ASSISTANT, 'session', team, id], s);
    void client.invalidateQueries({ queryKey: [ASSISTANT, 'sessions', team] });
    void client.invalidateQueries({ queryKey: [ASSISTANT, 'config', team] });
  };
  const send = useMutation<AssistantSession, Error, string>({
    mutationFn: async (message) => (await call<{ session: AssistantSession }>('sendMessage', { team, sessionId: id, message })).session,
    onSuccess: update,
  });
  const decide = useMutation<AssistantSession, Error, { proposalId: string; apply: boolean }>({
    mutationFn: async ({ proposalId, apply }) => (await call<{ session: AssistantSession }>(apply ? 'applyProposal' : 'rejectProposal',
      { team, sessionId: id, proposalId })).session,
    onSuccess: (s, { proposalId, apply }) => {
      update(s);
      const applied = s.proposals.find((p) => p.id === proposalId);
      if (apply && applied?.preview.podmioty.length) onParty(applied.preview.podmioty[0]);
    },
  });

  if (session.isLoading) return <CircularProgress size={24} />;
  if (session.error) return <Alert severity="error">{errorMessage(session.error)}</Alert>;
  const s = session.data!;
  return (
    <Stack spacing={1.5} data-testid="assistant-conversation">
      <Typography variant="caption" color="text.secondary">
        {s.model} · {s.usage.promptTokens.toLocaleString()} + {s.usage.completionTokens.toLocaleString()} tokenów · ta rozmowa {usd(s.usage.costUsd)}
        {' '}· zespół dziś {usd(s.usage.teamSpentTodayUsd)} z {usd(s.usage.dailyBudgetUsd)}
      </Typography>
      {s.events.filter((e) => e.kind !== 'tool-result').map((event) => <EventView key={event.id} event={event} session={s} />)}
      {s.status === 'RUNNING' && <Stack direction="row" spacing={1} alignItems="center"><CircularProgress size={16} /><Typography variant="body2">Asystent pracuje…</Typography></Stack>}
      {s.error && <Alert severity="error">{s.error}</Alert>}
      {s.proposals.map((p) => (
        <ProposalView key={p.id} proposal={p} busy={decide.isPending}
          onApply={() => decide.mutate({ proposalId: p.id, apply: true })}
          onReject={() => decide.mutate({ proposalId: p.id, apply: false })} onParty={onParty} />
      ))}
      {(s.noTransfer ?? []).map((n) => (
        <Alert key={n.id} severity="info" data-testid="assistant-no-transfer">
          <Typography variant="subtitle2">Nie przenosimy ({n.decision}): {n.title}</Typography>
          <Typography variant="body2">{n.reason}</Typography>
          {n.source && <Typography variant="body2"><b>Źródło:</b> {n.source}</Typography>}
        </Alert>
      ))}
      {s.cannotMap.map((c) => <CannotMapView key={c.id} entry={c} />)}
      {(send.error || decide.error) && <Alert severity="error" data-testid="assistant-error">{errorMessage(send.error ?? decide.error)}</Alert>}
      <Composer loading={send.isPending} disabled={s.status === 'RUNNING'} onSend={(text) => send.mutate(text)} testId="assistant-message" />
    </Stack>
  );
}

function EventView({ event, session }: { event: AssistantEvent; session: AssistantSession }) {
  if (event.kind === 'user' || event.kind === 'assistant') {
    const mine = event.kind === 'user';
    return (
      <Paper variant="outlined" sx={{ p: 1.5, bgcolor: mine ? 'action.hover' : 'background.paper', ml: mine ? 6 : 0, mr: mine ? 0 : 6 }}>
        <Typography variant="caption" color="text.secondary">{mine ? 'Ty' : 'Asystent'}</Typography>
        <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}><Rich text={event.text} /></Typography>
      </Paper>
    );
  }
  if (event.kind === 'tool') {
    const result = session.events.find((e) => e.kind === 'tool-result' && e.at >= event.at && e.text === event.text);
    return (
      <Accordion disableGutters variant="outlined" sx={{ '&:before': { display: 'none' } }}>
        <AccordionSummary expandIcon={<ExpandMoreIcon fontSize="small" />} sx={{ minHeight: 32, '& .MuiAccordionSummary-content': { my: 0.5 } }}>
          <Typography variant="caption" sx={{ fontFamily: 'monospace' }}>narzędzie {event.text} {shown(event.data.args).slice(0, 120)}</Typography>
        </AccordionSummary>
        <AccordionDetails>
          <Typography variant="caption" component="pre" sx={{ whiteSpace: 'pre-wrap', wordBreak: 'break-word', m: 0 }}>
            {shown(event.data.args)}{'\n\n→ '}{shown(result?.data.result)}
          </Typography>
        </AccordionDetails>
      </Accordion>
    );
  }
  if (event.kind === 'proposal' || event.kind === 'cannot_map' || event.kind === 'skip') return null;
  const severity = event.kind === 'error' || event.kind === 'budget' ? 'error' : event.kind === 'applied' ? 'success' : 'info';
  return <Alert severity={severity} sx={{ py: 0 }}>{event.text}</Alert>;
}

function ProposalView({ proposal, busy, onApply, onReject, onParty }: {
  proposal: Proposal; busy: boolean; onApply: () => void; onReject: () => void; onParty: (name: string) => void;
}) {
  const p = proposal.preview;
  return (
    <Paper variant="outlined" sx={{ p: 1.5, borderColor: proposal.status === 'PROPOSED' ? 'primary.main' : 'divider' }} data-testid="assistant-proposal">
      <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
        <Typography variant="subtitle2" sx={{ flexGrow: 1 }}>Propozycja: {proposal.title}</Typography>
        <Chip size="small" label={proposal.status === 'PROPOSED' ? 'czeka' : proposal.status === 'APPLIED' ? 'wgrana' : 'odrzucona'}
          color={proposal.status === 'APPLIED' ? 'success' : proposal.status === 'REJECTED' ? 'default' : 'primary'} />
        {proposal.status === 'PROPOSED' && (
          <>
            <Button size="small" variant="contained" disabled={busy} onClick={onApply} data-testid="proposal-apply">Wgraj</Button>
            <Button size="small" disabled={busy} onClick={onReject} data-testid="proposal-reject">Odrzuć</Button>
          </>
        )}
      </Stack>
      {proposal.summary && <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>{proposal.summary}</Typography>}
      <Typography variant="caption" color="text.secondary" component="div" sx={{ mt: 1 }}>
        {p.doWgrania.length} do wgrania · {p.juzJest.length} już jest · podmioty:{' '}
        {p.podmioty.map((name) => (
          <Chip key={name} size="small" variant="outlined" label={name} onClick={() => onParty(name)} sx={{ mr: 0.5, mb: 0.5 }} />
        ))}
      </Typography>
      <Table columns={['polecenie', 'decyzja', 'zrodlo']} headers={['Polecenie świata', 'Decyzja', 'Źródło (legacy)']} rows={p.polecenia} testId="proposal-commands" />
      <Typography variant="caption" color="text.secondary" component="div" sx={{ mt: 1 }}>Skutek w przepiętych miejscach (legacy / Party przed / Party po)</Typography>
      <Box sx={{ overflowX: 'auto' }}>
        <Box component="table" sx={tableSx} data-testid="proposal-effect">
          <thead><tr><th>Pytanie</th><th>Legacy</th><th>Party przed</th><th>Party po</th><th>Po</th></tr></thead>
          <tbody>
            {p.skutek.map((a) => (
              <tr key={a.pytanie}>
                <td>{a.pytanie}</td><td>{shown(a.legacy)}</td><td>{shown(a.partyPrzed)}</td><td>{shown(a.partyPo)}</td>
                <td><Chip size="small" label={a.po} color={VERDICT_COLOR[a.po] ?? 'default'} variant="outlined" /></td>
              </tr>
            ))}
          </tbody>
        </Box>
      </Box>
    </Paper>
  );
}

function CannotMapView({ entry }: { entry: CannotMap }) {
  return (
    <Alert severity="warning" data-testid="assistant-cannot-map">
      <Typography variant="subtitle2">Nie umiem zmapować: {entry.title}</Typography>
      <Typography variant="body2"><b>Fakt:</b> {entry.fact}</Typography>
      {entry.source && <Typography variant="body2"><b>Źródło:</b> {entry.source}</Typography>}
      <Typography variant="body2"><b>Brakuje:</b> {entry.missing}</Typography>
      <Typography variant="body2"><b>Do rozstrzygnięcia:</b> {entry.toDecide}</Typography>
    </Alert>
  );
}

const tableSx = {
  borderCollapse: 'collapse', fontSize: 12, width: '100%', mt: 0.5,
  '& td, & th': { border: 1, borderColor: 'divider', px: 0.75, py: 0.5, textAlign: 'left', verticalAlign: 'top' },
} as const;

function Table({ columns, headers, rows, testId }: { columns: string[]; headers: string[]; rows: Json[]; testId: string }) {
  return (
    <Box sx={{ overflowX: 'auto' }}>
      <Box component="table" sx={tableSx} data-testid={testId}>
        <thead><tr>{headers.map((h) => <th key={h}>{h}</th>)}</tr></thead>
        <tbody>{rows.map((row, i) => <tr key={i}>{columns.map((c) => <td key={c}>{shown(row[c])}</td>)}</tr>)}</tbody>
      </Box>
    </Box>
  );
}

/** „Widok Party”: a party of the new model with its roles, identifiers and relationships (with whom, which, from when to when). */
function PartyPanel({ query, onQuery }: { query: string | null; onQuery: (q: string) => void }) {
  const [text, setText] = useState(query ?? '');
  useEffect(() => { if (query) setText(query); }, [query]);
  const parties = useQuery<PartyCard[], Error>({
    queryKey: [ASSISTANT, 'party', query],
    queryFn: async () => (await call<{ parties: PartyCard[] }>('getParty', { idOrName: query })).parties,
    enabled: !!query,
  });
  return (
    <Paper variant="outlined" sx={{ p: 1.5 }} data-testid="party-view">
      <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1 }}>
        <Typography variant="subtitle2" sx={{ flexGrow: 1 }}>Widok Party</Typography>
        <TextField size="small" placeholder="Nazwa albo id podmiotu" value={text} onChange={(e) => setText(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter' && text.trim()) onQuery(text.trim()); }} inputProps={{ 'data-testid': 'party-query' }} />
        <Button size="small" onClick={() => text.trim() && onQuery(text.trim())}>Pokaż</Button>
      </Stack>
      {!query && <Typography variant="body2" color="text.secondary">Wybierz podmiot z propozycji albo wpisz jego nazwę.</Typography>}
      {parties.error && <Alert severity="error">{errorMessage(parties.error)}</Alert>}
      {parties.data?.length === 0 && <Typography variant="body2">Nowy model nie zna podmiotu „{query}”.</Typography>}
      {parties.data?.map((party) => (
        <Box key={party.id} sx={{ mb: 1.5 }} data-testid="party-card">
          <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
            <Typography variant="body1" sx={{ fontWeight: 600 }}>{party.nazwa}</Typography>
            <Chip size="small" label={party.typ} />
            {party.role.map((r) => <Chip key={r} size="small" color="primary" variant="outlined" label={r} />)}
            {party.identyfikatory.map((i) => <Chip key={i.typ + i.wartosc} size="small" variant="outlined" label={`${i.typ}: ${i.wartosc}`} />)}
          </Stack>
          {party.slupki && <Typography variant="caption" color="text.secondary">Słupki: {party.slupki.join(', ') || 'brak'}</Typography>}
          <Box component="table" sx={tableSx}>
            <thead><tr><th>Relacja</th><th>Kierunek</th><th>Druga strona</th><th>Od</th><th>Do</th><th>Obowiązuje</th></tr></thead>
            <tbody>
              {party.relacje.map((r) => (
                <tr key={r.id}>
                  <td>{r.relacja}</td><td>{r.kierunek === 'do' ? '→' : '←'}</td>
                  <td><Button size="small" sx={{ p: 0, minWidth: 0, textTransform: 'none' }} onClick={() => onQuery(r.drugaStrona.nazwa ?? r.drugaStrona.id)}>{r.drugaStrona.nazwa ?? r.drugaStrona.id}</Button>{r.drugaStrona.role ? ` (${r.drugaStrona.role.join(', ')})` : ''}</td>
                  <td>{r.od}</td><td>{r.do ?? '—'}</td><td>{r.obowiazuje ? 'tak' : 'nie'}</td>
                </tr>
              ))}
            </tbody>
          </Box>
          {party.relacjiRazem > party.relacje.length && <Typography variant="caption">…i {party.relacjiRazem - party.relacje.length} więcej</Typography>}
        </Box>
      ))}
    </Paper>
  );
}
