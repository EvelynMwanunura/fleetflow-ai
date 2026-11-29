
# FleetFlow AI

**AI-Powered Fleet & Logistics Management Platform**

FleetFlow AI is a modern, cloud-ready fleet and transport management platform designed to help transport and logistics companies streamline their operations using intelligent automation and AI-powered insights.

## Vision

To simplify fleet management, improve transport visibility, and enable smarter operational decisions through AI and automation.

## Core Features

- Fleet and vehicle management
- Driver management
- Transport and dispatch management
- Trip and delivery tracking
- Vehicle maintenance management
- Fuel management
- Operational reporting and analytics
- AI-powered operations assistant

## Technology Stack

| Component | Technology |
|---|---|
| Frontend | React + TypeScript |
| Backend | Java + Spring Boot |
| Database | PostgreSQL |
| AI | OpenAI API |
| Automation | n8n |
| Containerisation | Docker |
| Version Control | Git + GitHub |
| Cloud Hosting | AWS (planned) |

## Project Structure

```text
fleetflow-ai/
├── frontend/
├── backend/
├── infrastructure/
├── docs/
├── .gitignore
└── README.md
```

## Development Status

The backend now includes tenant-aware vehicle and fleet operations, authentication,
invitations, finance workflows, migrations, and H2/PostgreSQL test configurations.
This is an implementation milestone, not a production-readiness certification.
Review the operational and security limitations in the documentation before
deploying.

- [Local development](docs/LOCAL_DEVELOPMENT.md)
- [API reference](docs/API.md)
- [Database and migrations](docs/DATABASE.md)
- [Security and tenancy](docs/SECURITY_AND_TENANCY.md)
- [Development log](docs/DEVELOPMENT_LOG.md)

## Development Approach

FleetFlow AI is being developed as a multi-tenant SaaS application, allowing multiple transport and logistics companies to operate securely on one platform.

Company-specific configurations will allow the platform to adapt to different business requirements.

## Security

Security, tenant isolation, role-based access control and data protection are core architectural requirements.

## License

All rights reserved. Licensing will be determined before public distribution.
