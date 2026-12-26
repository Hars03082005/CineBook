import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api/axios';

export default function LandingPage() {
  const [movies, setMovies] = useState([]);
  const [requestState, setRequestState] = useState('loading');
  const [search, setSearch] = useState('');
  const [genre, setGenre] = useState('');
  const signedIn = Boolean(localStorage.getItem('token'));

  useEffect(() => {
    const controller = new AbortController();
    api.get('/api/movies', { signal: controller.signal })
      .then(({ data }) => {
        setMovies(data.data ?? []);
        setRequestState('ready');
      })
      .catch(() => {
        if (!controller.signal.aborted) setRequestState('error');
      });
    return () => controller.abort();
  }, []);

  const featured = movies.find(movie => movie.posterUrl) ?? movies[0];
  const genres = [...new Set(movies.map(movie => movie.genre).filter(Boolean))].sort();
  const visible = movies.filter(movie =>
    (!genre || movie.genre === genre) &&
    movie.title.toLowerCase().includes(search.trim().toLowerCase())
  );

  return (
    <div className="cinema-home">
      <header className="cinema-header">
        <Link className="cinema-logo" to="/">Cine<span>Book</span></Link>
        <nav aria-label="Main navigation">
          <a href="#now-showing">Now showing</a>
          {signedIn ? <>
            <Link to="/my-bookings">My bookings</Link>
            <Link to="/profile">Profile</Link>
          </> : <Link to="/user-login">Sign in</Link>}
          <Link to={localStorage.getItem('role') === 'ADMIN' ? '/admin' : '/admin-login'}>Admin</Link>
        </nav>
      </header>

      <main>
        <section className="cinema-hero">
          {featured?.posterUrl && <img src={featured.posterUrl} alt="" className="cinema-backdrop" />}
          <div className="cinema-hero-copy">
            <p className="cinema-kicker">{featured ? 'Featured film' : 'CineBook'}</p>
            <h1>{featured?.title ?? 'Find your next film'}</h1>
            {featured && <p className="cinema-meta">
              {[featured.genre, featured.language, featured.durationMinutes && `${featured.durationMinutes} min`]
                .filter(Boolean).join(' ? ')}
            </p>}
            {featured?.description && <p>{featured.description}</p>}
            {featured
              ? <Link className="cinema-button" to={`/movies/${featured.id}/shows`}>View showtimes</Link>
              : <a className="cinema-button" href="#now-showing">Browse films</a>}
          </div>
        </section>

        <section className="cinema-catalog" id="now-showing">
          <div className="cinema-catalog-heading">
            <h2>Now showing</h2>
            <div className="cinema-filters">
              <input type="search" aria-label="Search films" placeholder="Search by title"
                value={search} onChange={event => setSearch(event.target.value)} />
              <select aria-label="Filter by genre" value={genre} onChange={event => setGenre(event.target.value)}>
                <option value="">All genres</option>
                {genres.map(value => <option key={value}>{value}</option>)}
              </select>
            </div>
          </div>

          {requestState === 'loading' && <p role="status">Loading the film catalog?</p>}
          {requestState === 'error' && <p role="alert">The film catalog is unavailable. Refresh to try again.</p>}
          {requestState === 'ready' && !visible.length && <p>No films match your selection.</p>}
          <div className="cinema-films">
            {visible.map(movie => (
              <Link className="cinema-film" key={movie.id} to={`/movies/${movie.id}/shows`}>
                <div className="cinema-film-art">
                  {movie.posterUrl ? <img src={movie.posterUrl} alt="" loading="lazy" />
                    : <span aria-hidden="true">{movie.title.slice(0, 1)}</span>}
                </div>
                <div className="cinema-film-copy">
                  <h3>{movie.title}</h3>
                  <p>{[movie.genre, movie.language].filter(Boolean).join(' ? ')}</p>
                </div>
              </Link>
            ))}
          </div>
        </section>
      </main>
    </div>
  );
}
