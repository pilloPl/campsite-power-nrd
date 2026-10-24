import {
  Accordion, AccordionDetails, AccordionSummary, Alert, Box, Checkbox, Chip, FormControlLabel, Stack, ToggleButton,
  ToggleButtonGroup, Typography,
} from '@mui/material';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import { useQuery } from '@tanstack/react-query';
import { post } from '../../api/client';
import { useApiMutation } from '../../api/hooks';
import { ActionButton } from '../../components/ActionButton';
import { QueryState, Section } from '../../components/Page';

/** Read of the lever screen; not in the generated schema (src/api/schema.d.ts is not regenerated for it). */
export const LEVER_PATH = '/api/console/acceptanceLever/getAcceptanceLever';
const RECENT = 20;

type Line = Record<string, unknown>;

export interface AcceptanceLever {
  answering: 'legacy' | 'party';
  comparing: boolean;
  answerKey: string;
  answerValue: string | null;
  compareKey: string;
  compareValue: string | null;
  startUpModel: string;
  agreed: number;
  different: number;
  unknown: number;
  reconciliationDirectory: string;
  recentDifferences: Line[];
  recentUnknown: Line[];
}

const MODELS = [
  { value: 'legacy', label: 'Legacy model' },
  { value: 'party', label: 'Party model' },
] as const;

async function readLever(): Promise<AcceptanceLever> {
  const call = post as unknown as (path: string, body: unknown) => Promise<{ lever: AcceptanceLever }>;
  return (await call(LEVER_PATH, { recent: RECENT })).lever;
}

const shown = (value: unknown) => (value === undefined ? '' : typeof value === 'string' ? value : JSON.stringify(value));

function Lines({ lines, columns, testId, empty }: { lines: Line[]; columns: string[]; testId: string; empty: string }) {
  if (lines.length === 0) return <Typography variant="body2" color="text.secondary" data-testid={testId}>{empty}</Typography>;
  return (
    <Box sx={{ overflowX: 'auto' }} data-testid={testId}>
      <Box component="table" sx={{ borderCollapse: 'collapse', fontSize: 12, width: '100%',
        '& td, & th': { border: 1, borderColor: 'divider', px: 0.75, py: 0.5, textAlign: 'left', verticalAlign: 'top' } }}>
        <thead><tr>{columns.map((column) => <th key={column}>{column}</th>)}</tr></thead>
        <tbody>
          {lines.map((line, index) => (
            <tr key={index}>{columns.map((column) => <td key={column}>{shown(line[column])}</td>)}</tr>
          ))}
        </tbody>
      </Box>
    </Box>
  );
}

/**
 * Lever of card acceptance: which model answers the callers (legacy or Party), whether both are asked and compared,
 * and under it the reconciliation, collapsed. The lever is two system properties, moved through the same operation
 * as in "System properties" (audited as CONFIG_CHANGE); it takes effect at the next question, without a restart.
 */
export function AcceptanceLeverSection() {
  const lever = useQuery<AcceptanceLever, Error>({ queryKey: [LEVER_PATH], queryFn: readLever, refetchInterval: 5_000, gcTime: 0 });
  const setProperty = useApiMutation('/api/console/administration/setSystemProperty', {
    invalidates: [LEVER_PATH, '/api/console/administration/getSystemProperties'],
    success: (r) => `${r.property?.key ?? 'Lever'} = ${r.property?.value ?? ''}`,
  });
  const data = lever.data;
  const move = (key: string | undefined, value: string) => setProperty.mutate({ key, value });

  return (
    <Section
      title="Card acceptance lever"
      testId="acceptance-lever"
      actions={<ActionButton label="Refresh" onClick={() => void lever.refetch()} testId="lever-refresh" />}
    >
      <QueryState isLoading={lever.isLoading} error={lever.error}>
        {data && (
          <Stack spacing={2}>
            <Stack direction="row" spacing={3} alignItems="center" flexWrap="wrap" useFlexGap>
              <Box>
                <Typography variant="caption" color="text.secondary" component="div">Which model answers</Typography>
                <ToggleButtonGroup
                  exclusive size="small" color="primary" value={data.answering} aria-label="Which model answers"
                  data-testid="lever-answering" disabled={setProperty.isPending}
                  onChange={(_, value: string | null) => { if (value && value !== data.answering) move(data.answerKey, value); }}
                >
                  {MODELS.map((model) => <ToggleButton key={model.value} value={model.value}>{model.label}</ToggleButton>)}
                </ToggleButtonGroup>
              </Box>
              <FormControlLabel
                label="Compare (reconciliation)"
                control={(
                  <Checkbox
                    checked={data.comparing} disabled={setProperty.isPending} data-testid="lever-compare"
                    onChange={(e) => move(data.compareKey, String(e.target.checked))}
                  />
                )}
              />
              <Typography variant="body2" data-testid="lever-position">
                Now: <b>{data.answering}</b>{data.comparing ? ' answers, both models compared' : ' answers, no comparison'}
              </Typography>
            </Stack>
            <Alert severity="info" variant="outlined">
              {data.answerKey} = {data.answerValue ?? <i>not set → start-up model {data.startUpModel}</i>},{' '}
              {data.compareKey} = {data.compareValue ?? <i>not set → false</i>}. A move takes effect at the next question
              about card acceptance, without a restart; the router logs it („Card acceptance lever: … → …”). When the
              Party model does not know a card or a pedestal, the legacy model answers and the question counts as unknown.
              Only questions go to the Party model: changes made in the console reach the legacy model only.
            </Alert>
            <Accordion disableGutters variant="outlined" data-testid="reconciliation">
              <AccordionSummary expandIcon={<ExpandMoreIcon />} aria-controls="reconciliation-details">
                <Stack direction="row" spacing={1} alignItems="center" data-testid="reconciliation-summary">
                  <Typography variant="subtitle2" sx={{ mr: 1 }}>Reconciliation since the start</Typography>
                  <Chip size="small" color="success" variant="outlined" label={`${data.agreed} agreed`} />
                  <Chip size="small" color={data.different > 0 ? 'error' : 'default'} variant="outlined" label={`${data.different} different`} />
                  <Chip size="small" color={data.unknown > 0 ? 'warning' : 'default'} variant="outlined" label={`${data.unknown} unknown`} />
                </Stack>
              </AccordionSummary>
              <AccordionDetails id="reconciliation-details">
                <Stack spacing={1.5}>
                  <Typography variant="body2" color="text.secondary">
                    Last {RECENT} lines of today&apos;s files, newest first; files in {data.reconciliationDirectory}{' '}
                    (acceptance-differences-&lt;day&gt;.jsonl, acceptance-unknown-&lt;day&gt;.jsonl).
                  </Typography>
                  <Typography variant="subtitle2">Differences</Typography>
                  <Lines lines={data.recentDifferences} testId="reconciliation-differences" empty="No differences today."
                    columns={['at', 'question', 'input', 'answering', 'legacy', 'party', 'diff']} />
                  <Typography variant="subtitle2">Unknown to the Party model</Typography>
                  <Lines lines={data.recentUnknown} testId="reconciliation-unknown" empty="No unknown questions today."
                    columns={['at', 'question', 'input', 'answering', 'reason']} />
                </Stack>
              </AccordionDetails>
            </Accordion>
          </Stack>
        )}
      </QueryState>
    </Section>
  );
}

