SELECT "Front Office Reference" = TX.FrontOfficeReference
    , "GIN Reference" = ISNULL(RTRIM(TX.GinReference), '')
    , "Gloss Reference" = ISNULL(RTRIM(TX.GlossIntReference), '')
    , "Version" = TX.Version
    , "Transaction Type" = RTRIM(TT.[Name])
    , "Settlement Account" = ISNULL(TX.[SettlementAccount], '')
    , "Booking Source" = RTRIM(BS.[DisplayName])
FROM [Trading].[Transaction] TX
    INNER JOIN [Trading].[TransactionType] TT
ON TX.Type = TT.Id
    LEFT OUTER JOIN [Trading].[BookingSource] BS
    ON BS.Id = TX.BookingSource
WHERE 1=1
--FILTER_CRITERIA
{
    Front Office Reference = TX.FrontOfficeReference
    GIN Reference = TX.GinReference
}
