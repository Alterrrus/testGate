/*
 * testGate - reference MSSQL schema.
 *
 * The three procedures below document the contract expected by the service. Replace the
 * bodies with the real business logic of the target system, keep the signatures:
 *
 *   dbo.procedure1 @request_id NVARCHAR(100), @payload NVARCHAR(MAX)
 *   dbo.procedure2 @batch_size INT             -> result set (id, request_id, payload)
 *   dbo.procedure3 @id BIGINT
 *
 * Apply with:
 *   docker exec -i testgate-mssql /opt/mssql-tools18/bin/sqlcmd \
 *       -S localhost -U sa -P 'YourStrong!Passw0rd' -C -i /sql/mssql-procedures.sql
 */

IF DB_ID(N'testgate') IS NULL
BEGIN
    CREATE DATABASE testgate;
END
GO

USE testgate;
GO

IF OBJECT_ID(N'dbo.testgate_results', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.testgate_results (
        id         BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT pk_testgate_results PRIMARY KEY,
        request_id NVARCHAR(100)         NOT NULL,
        payload    NVARCHAR(MAX)         NOT NULL,
        created_at DATETIME2(3)          NOT NULL CONSTRAINT df_testgate_results_created_at DEFAULT SYSUTCDATETIME(),
        read_at    DATETIME2(3)          NULL
    );

    CREATE INDEX ix_testgate_results_unread ON dbo.testgate_results (id) WHERE read_at IS NULL;
END
GO

CREATE OR ALTER PROCEDURE dbo.procedure1
    @request_id NVARCHAR(100),
    @payload    NVARCHAR(MAX)
AS
BEGIN
    SET NOCOUNT ON;

    -- Real processing happens here. In the reference schema the outcome of the processing
    -- is queued for procedure2 straight away.
    INSERT INTO dbo.testgate_results (request_id, payload)
    VALUES (@request_id, @payload);
END
GO

CREATE OR ALTER PROCEDURE dbo.procedure2
    @batch_size INT = 100
AS
BEGIN
    SET NOCOUNT ON;

    SELECT TOP (@batch_size) id, request_id, payload
    FROM dbo.testgate_results
    WHERE read_at IS NULL
    ORDER BY id;
END
GO

CREATE OR ALTER PROCEDURE dbo.procedure3
    @id BIGINT
AS
BEGIN
    SET NOCOUNT ON;

    UPDATE dbo.testgate_results
       SET read_at = SYSUTCDATETIME()
     WHERE id = @id
       AND read_at IS NULL;
END
GO
