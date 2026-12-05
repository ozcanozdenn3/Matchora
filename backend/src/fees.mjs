// Token fees (TKN). Single source of truth for the backend and the public /v1/config response.
// Publishing costs grow with what is published; every entry (match, tournament, community, club, venue booking) costs `join`.
// A booking's price itself is never taken in tokens: it is paid at the venue.
export const FEES = Object.freeze({ team: 50, community: 50, venueApplication: 50, tournament: 20, listing: 10, join: 5 });
export const ENTRY_LABELS = Object.freeze({ tournament: 'Turnuva katılım ücreti', community: 'Topluluk katılım ücreti', team: 'Kulüp katılım ücreti', booking: 'Rezervasyon ücreti' });
