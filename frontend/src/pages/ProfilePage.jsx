import { useEffect, useState } from 'react';
import Navbar from '../components/Navbar';
import api from '../api/axios';

export default function ProfilePage() {
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    api.get('/api/auth/profile').then(({ data }) => setProfile(data.data)).catch(() => setError(true));
  }, []);

  return <>
    <Navbar />
    <main className="cinema-catalog">
      <h1>Profile</h1>
      {error && <p role="alert">Your profile could not be loaded.</p>}
      {!error && !profile && <p role="status">Loading your profile?</p>}
      {profile && <dl className="profile-details">
        <dt>Name</dt><dd>{profile.name}</dd>
        <dt>Email</dt><dd>{profile.email}</dd>
        {profile.phone && <><dt>Phone</dt><dd>{profile.phone}</dd></>}
        <dt>Role</dt><dd>{profile.role}</dd>
      </dl>}
    </main>
  </>;
}
