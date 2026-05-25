# PSX Library

## Design Document

| | |
|---|---|
| **WRITTEN BY** | Andrew Atheron \| Alex Radefeld |
| **WRITTEN FOR** | Senior Project — Jason James |
| **DATE** | Apr 22, 2026 |

---

## Sections

PSX Library consists of several different aspects, all of which are described in detail below

---

## Architecture

The architecture of the:

### Database

The database is a cloud-hosted Postgres database through AWS that includes a private database server to host the actual database and a public  ec2 instance of a bastion server to provide an endpoint to access the database from a nonlocal instance using SSH.

### Backend

Our backend is using the Spring Boot framework and consists of multiple layers consisting of a repository layer for accessing and managing the database, a service layer for providing business logic related to the use and connection to the API’s, a model layer for representing the objects we use, and the config layer to layout the security and web config used, and the controller layer for routing and handling.

### Frontend

Our frontend uses the React framework which helps to modularize all the pieces of our frontend. The build tool for the project is Vite, routing is done through React Router, and the styling uses Tailwind CSS. This is a single-page application that is based around main.tsx and provides routes to other pages from there.

---

## Flow

The flow of the project starts at the sign in and session creation. The user signs in with Microsoft and is then redirected with the tokens in the URL. The frontend saves those in localstorage so they can be used in future calls to the backend. When the user uses the web application they have the opportunity to link Steam and Playstation in the same ways and each action done triggers a fetch to the backend when the backend returns the data needed. When the backend receives the calls for any information the frontend needs it calls the external services (Xbox, Playstation, Steam, RAWG) if the information it needs is new or old in the database or reads from the database if those values are saved. The broad flow is {PSX frontend page - REST API - backend - external APIs or Postgres}.

---

## Data

The data used is in a PostgreSQL database that is managed via Hibernate so the schema is auto updated and managed by the JPA entities. The tables used include “users” which store user accounts including XUID, username, gamerpic, and steam_id. There is a “games” table for storing game information centrally which includes Xbox/Steam identifiers, name, description, box art URL, and comma-separated genres. There is a “user-games” table for linking users to games and providing playtime and last-played timestamps. Finally there is a “cached_xbox_data” that stores the JSON returned for things such as friends libraries so that things that do not need to be stored can still be cached for quick access if accessed again quickly.

---

## UX

We effectively implemented a user friendly interface that consists of a landing page for unauthenticated users that provides details on the website and allows users to login. After login, users are then able to view their dashboard, which we crafted to be easy to understand, with games on the left with their respective platform badge and the friends list, login for other platforms, and recommended games on the right. Clicking on friends takes you to their library and clicking on games takes you to information about the game so it is a logical layout with low nesting of pages allowing for easy traversal.

---

## Testing

The testing for this project is set up so the frontend uses Vitest as the test runner. React Testing Library is used for the component testing as backend.test.ts tests the callbackend features and the callgamedetails. It mocks the fetch features and tests the output. The MicrosoftCallback.test.tsx is able to test the login features and verifies the UI is returned on success.

The backend testing is done through JUnit5 and Mockito. XboxAuthControllerTest tests the XboxAuthController by creating mock dependencies and then passing those in separate requests with some dependencies missing checking for failure status.

---

## Security

Security for this project is done in both frontend, backend, and the database.

For the backend the routes that pass through /api/secure-data require authentication. This authentication is done through JWT validation through Auth0. The frontend is protected lightly by values stored in localstorage and when those are not available it redirects to the landing page. The database is protected by SSH keys that must be passed to create the SSH session.

---

## Impact

Ethical impacts to the team was learning to protect the data that is returned as we are then in control of the data of the users who expect us to keep it hidden. For the professional side we were both able to learn a lot about the frameworks and languages used along with the project setup. Getting to implement what we have learned, along with learning a lot more that was not covered in the classes we have taken, have been amazing to set us up for our post-college experience.

---

## Screen Shots

<p align="center">
  <img src="images/homepage.png" alt="" width="800" />
</p>

<p align="center">
  <img src="images/game%20details.png" alt="" width="800" />
</p>

<p align="center">
  <img src="images/friends%20library.png" alt="" width="800" />
</p>
