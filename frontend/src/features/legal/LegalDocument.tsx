import { usePageTitle } from '@/lib/usePageTitle'

export type LegalSection = { title: string; body: string[] }

export function LegalDocument({ title, effectiveDate, sections }: { title: string; effectiveDate: string; sections: LegalSection[] }) {
  usePageTitle(title)
  return (
    <article className="mx-auto max-w-2xl space-y-6 px-4 py-10">
      <header>
        <h1 className="text-2xl font-bold">{title}</h1>
        <p className="mt-1 text-sm text-muted-foreground">시행일 {effectiveDate}</p>
      </header>
      {sections.map((section) => (
        <section key={section.title} className="space-y-2">
          <h2 className="font-bold">{section.title}</h2>
          {section.body.map((text) => (
            <p key={text} className="text-sm text-muted-foreground">{text}</p>
          ))}
        </section>
      ))}
    </article>
  )
}
