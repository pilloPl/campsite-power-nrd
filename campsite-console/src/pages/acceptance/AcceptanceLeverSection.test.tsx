import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { AcceptanceLeverSection, LEVER_PATH, type AcceptanceLever } from './AcceptanceLeverSection';
import { adminUser, fakeBackend } from '../../test/backend';
import { renderWithProviders } from '../../test/render';

const SET_PROPERTY = '/api/console/administration/setSystemProperty';

const atStart: AcceptanceLever = {
  answering: 'legacy', comparing: false, answerKey: 'AcceptanceAnswer', answerValue: null,
  compareKey: 'AcceptanceCompare', compareValue: null, startUpModel: 'legacy', agreed: 12, different: 1, unknown: 3,
  reconciliationDirectory: '/tmp/campsite-acceptance',
  recentDifferences: [{ at: '2026-10-24T18:00:00Z', question: 'isCardAcceptedAt', input: { card: '77000001' },
    answering: 'party', legacy: true, party: false, diff: 'true → false' }],
  recentUnknown: [],
};

function backend(lever: AcceptanceLever = atStart) {
  return fakeBackend({
    '/api/console/auth/currentUser': { user: adminUser },
    [LEVER_PATH]: { lever },
    [SET_PROPERTY]: (body: { key: string; value: string }) => ({ property: body }),
  });
}

describe('card acceptance lever', () => {
  it('shows the start-up position and the reconciliation counters', async () => {
    backend();
    renderWithProviders(<AcceptanceLeverSection />);

    expect(await screen.findByTestId('lever-position')).toHaveTextContent('Now: legacy answers, no comparison');
    expect(screen.getByText(/not set → start-up model legacy/)).toBeInTheDocument();
    expect(screen.getByTestId('reconciliation-summary')).toHaveTextContent('12 agreed1 different3 unknown');
  });

  it('moves the lever to the Party model through the system property', async () => {
    const calls = backend();
    renderWithProviders(<AcceptanceLeverSection />);

    await userEvent.click(await screen.findByRole('button', { name: 'Party model' }));

    await waitFor(() => expect(calls.callsTo(SET_PROPERTY)).toHaveLength(1));
    expect(calls.callsTo(SET_PROPERTY)[0].body).toEqual({ key: 'AcceptanceAnswer', value: 'party' });
  });

  it('switches the comparison on through the system property', async () => {
    const calls = backend();
    renderWithProviders(<AcceptanceLeverSection />);

    await userEvent.click(within(await screen.findByTestId('lever-compare')).getByRole('checkbox'));

    await waitFor(() => expect(calls.callsTo(SET_PROPERTY)).toHaveLength(1));
    expect(calls.callsTo(SET_PROPERTY)[0].body).toEqual({ key: 'AcceptanceCompare', value: 'true' });
  });

  it('lists the last differences when the reconciliation is unfolded', async () => {
    backend({ ...atStart, answering: 'party', comparing: true, answerValue: 'party', compareValue: 'true' });
    renderWithProviders(<AcceptanceLeverSection />);

    await userEvent.click(await screen.findByText('Reconciliation since the start'));

    const differences = await screen.findByTestId('reconciliation-differences');
    expect(differences).toHaveTextContent('isCardAcceptedAt');
    expect(differences).toHaveTextContent('true → false');
    expect(screen.getByTestId('reconciliation-unknown')).toHaveTextContent('No unknown questions today.');
  });
});
