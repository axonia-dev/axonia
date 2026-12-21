const DAY = new Intl.DateTimeFormat("en-GB", {
  day: "numeric",
  month: "short",
  year: "numeric",
});

const MOMENT = new Intl.DateTimeFormat("en-GB", {
  day: "numeric",
  month: "short",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  hourCycle: "h23",
});

export function releasedOn(at: Date): string {
  return `Released ${DAY.format(at)}`;
}

export function moment(at: Date): string {
  return MOMENT.format(at);
}
