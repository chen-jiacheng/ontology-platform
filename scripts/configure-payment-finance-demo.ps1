param(
    [string]$ApiBase = "http://127.0.0.1:18080/api/v1",
    [string]$OntologyId = "01M021WMWC9E3EGPJSNTWQQRS1",
    [string]$DataSourceId = "01M021W9NZX4J3AVKPY6XG6768"
)

$ErrorActionPreference = "Stop"
$headers = @{ "X-User-Id" = "platform.admin"; "X-Role" = "PLATFORM_ADMIN" }
$metadata = Invoke-RestMethod "$ApiBase/data-sources/$DataSourceId/metadata" -Headers $headers
$ontology = Invoke-RestMethod "$ApiBase/ontologies/$OntologyId" -Headers $headers

$objectTables = @{
    business_line = "dim_business_line"
    product = "dim_product"
    merchant = "dim_merchant"
    channel = "dim_channel"
    payment_daily = "finance_monthly_performance"
    monthly_budget = "finance_monthly_performance"
}

$fieldAliases = @{
    "business_line.business_line_id" = "business_line_code"
    "product.product_id" = "product_code"
    "product.business_line_id" = "business_line_code"
    "merchant.merchant_id" = "merchant_code"
    "channel.channel_id" = "channel_code"
}

$saved = 0
function Save-Mapping([string]$kind, [string]$code, $table, $field) {
    $body = @{
        elementKind = $kind
        elementCode = $code
        dataSourceId = $DataSourceId
        sourceObjectId = $table.id
        sourceFieldId = if ($null -eq $field) { $null } else { $field.id }
    } | ConvertTo-Json
    Invoke-RestMethod "$ApiBase/ontologies/$OntologyId/draft/mappings" -Method Post -Headers $headers -ContentType "application/json" -Body $body | Out-Null
    $script:saved++
}

foreach ($semanticObject in $ontology.draftSnapshot.objects) {
    $tableName = $objectTables[$semanticObject.key]
    if (-not $tableName) { continue }
    $table = $metadata.objects | Where-Object objectName -eq $tableName
    if (-not $table) { throw "Metadata object not found: $tableName" }
    Save-Mapping "OBJECT" $semanticObject.key $table $null
    foreach ($property in $semanticObject.properties) {
        $elementCode = "$($semanticObject.key).$($property.code)"
        $fieldName = $fieldAliases[$elementCode]
        if (-not $fieldName) { $fieldName = $property.code }
        $field = $table.fields | Where-Object fieldName -eq $fieldName
        if ($field) { Save-Mapping "PROPERTY" $elementCode $table $field }
    }
}

$factView = $metadata.objects | Where-Object objectName -eq "finance_monthly_performance"
foreach ($metric in $ontology.draftSnapshot.metrics) {
    $field = $factView.fields | Where-Object fieldName -eq $metric.code
    if ($field) { Save-Mapping "METRIC" $metric.code $factView $field }
}

$mappings = Invoke-RestMethod "$ApiBase/ontologies/$OntologyId/draft/mappings" -Headers $headers
[pscustomobject]@{
    saved = $saved
    total = @($mappings).Count
    objectMappings = @($mappings | Where-Object elementKind -eq "OBJECT").Count
    propertyMappings = @($mappings | Where-Object elementKind -eq "PROPERTY").Count
    metricMappings = @($mappings | Where-Object elementKind -eq "METRIC").Count
} | ConvertTo-Json
