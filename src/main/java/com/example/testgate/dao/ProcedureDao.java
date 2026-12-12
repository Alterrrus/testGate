package com.example.testgate.dao;

import java.util.List;

/**
 * JDBC access to the three MSSQL stored procedures of the integration.
 */
public interface ProcedureDao {

	/** Calls procedure1 with the payload of an incoming request. */
	void callProcedure1(String requestId, String payloadJson);

	/** Calls procedure2 and returns the results of procedure1 that are not delivered yet. */
	List<ListenerResult> callProcedure2(int batchSize);

	/** Calls procedure3 to confirm that a result has been consumed. */
	void callProcedure3(long resultId);

}
