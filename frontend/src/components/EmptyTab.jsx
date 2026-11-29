/**
 * Stand-in content for a tab whose screen hasn't been built yet.
 * Each screen task replaces its EmptyTab in App.jsx with the real screen.
 */
export default function EmptyTab({ title, description }) {
  return (
    <section className="empty-tab">
      <h1>{title}</h1>
      <p>{description}</p>
    </section>
  )
}
