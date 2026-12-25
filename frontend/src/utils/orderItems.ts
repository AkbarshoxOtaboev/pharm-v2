export function splitOrderItems<T extends { isBonus?: boolean }>(items?: T[] | null) {
  const list = items || []
  return {
    paid: list.filter((item) => !item.isBonus),
    bonus: list.filter((item) => Boolean(item.isBonus)),
  }
}
