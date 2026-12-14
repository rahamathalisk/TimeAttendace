export function kuwaitToday(): string {
  return new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Kuwait', year: 'numeric', month: '2-digit', day: '2-digit'
  }).format(new Date());
}
