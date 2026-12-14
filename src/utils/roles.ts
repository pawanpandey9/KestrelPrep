const ROLE_LABELS: Record<string, string> = {
  tech: 'Technology',
  mechanical: 'Mechanical',
  ca: 'CA / Finance',
  sales: 'Sales',
  datascience: 'Data Science & AI',
}

export function getRoleDisplayName(role?: string | null): string {
  if (!role) return 'Not specified'
  const normalized = role.trim().toLowerCase()
  return ROLE_LABELS[normalized] || role
}
