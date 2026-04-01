# asignador-bolsa

Estructura base Maven para un proyecto Java de asignación de plazas con:

- Entrada Excel
- Trazabilidad SQLite
- Salidas en Excel
- Preparado para futura interfaz gráfica

## Estructura de carpetas

- `input/`: archivos de entrada (`plazas.xlsx`, `solicitudes.xlsx`, `*_tramo.xlsx`)
- `output/`: resultados generados
- `db/`: base SQLite
- `logs/`: logs de ejecución

## Requisitos

- Java 17+
- Maven 3.9+

## Compilación

```bash
mvn clean package
```
